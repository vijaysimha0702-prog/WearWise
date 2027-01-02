"""WearWise single-user server. Bind to loopback behind HTTPS, one worker."""
import base64, io, os, secrets, time, threading, re
from urllib.parse import urlsplit
import httpx
from fastapi import FastAPI, Request, HTTPException, Depends
from PIL import Image, ImageOps
from pydantic import BaseModel, Field, model_validator

def auth(request:Request):
    key=os.getenv('LOOK_TOKEN','')
    if len(key)<24 or not secrets.compare_digest(request.headers.get('authorization','').encode(),('Bearer '+key).encode()):
        raise HTTPException(401,'Check server access code')

app=FastAPI(dependencies=[Depends(auth)],docs_url=None,redoc_url=None,openapi_url=None)
cache={}
lock=threading.Lock()

class Item(BaseModel):
    type:str=Field(min_length=1,max_length=60)
    colour:str=Field(min_length=1,max_length=40)
    pattern:str=Field(default='unknown',max_length=50)
    audience:str=Field(default='unisex',max_length=30)
    box:list[float]=Field(min_length=4,max_length=4)
    @model_validator(mode='after')
    def valid(self):
        l,t,r,b=self.box
        if not (0<=l<r<=1 and 0<=t<b<=1 and self.type.strip() and self.colour.strip()):
            raise ValueError('Invalid region')
        return self

class Detection(BaseModel):
    items:list[Item]=Field(max_length=15)

class Query(BaseModel):
    index:int=Field(ge=0)
    type:str=Field(min_length=1,max_length=60)
    colour:str=Field(min_length=1,max_length=40)
    similar:bool=False
    complement:bool=False
    exclude:list[str]=Field(default_factory=list,max_length=500)

def jpeg(im):
    buf=io.BytesIO()
    im.convert('RGB').save(buf,'JPEG',quality=89)
    return buf.getvalue()

def detect(data):
    model=os.getenv('VISION_MODEL')
    if not model: raise HTTPException(503,'Vision model is not configured')
    r=httpx.post('http://127.0.0.1:11434/api/generate',timeout=85,json={
        'model':model,'stream':False,'format':Detection.model_json_schema(),
        'prompt':'Return JSON items for each visible garment, footwear pair and accessory. Use specific type, colour, pattern, audience (menswear, womenswear, unisex or unknown based only on clothing design), box [left,top,right,bottom] normalized 0 to 1. Skip uncertain regions. Do not infer personal attributes.',
        'images':[base64.b64encode(data).decode()]})
    r.raise_for_status()
    return Detection.model_validate_json(r.json()['response'])

def cleanup():
    with lock:
        for k in list(cache):
            if cache[k][0]<=time.monotonic(): del cache[k]

@app.post('/looks')
async def upload(request:Request):
    data=bytearray()
    async for part in request.stream():
        if len(data)+len(part)>3000000: raise HTTPException(413,'Image too large')
        data.extend(part)
    try:
        with Image.open(io.BytesIO(data),formats=['JPEG']) as im:
            if im.width*im.height>4000000: raise ValueError()
            clean=jpeg(ImageOps.exif_transpose(im))
    except (OSError,ValueError,Image.DecompressionBombError):
        raise HTTPException(400,'Invalid JPEG')
    import asyncio
    try: result=await asyncio.to_thread(detect,clean)
    except (httpx.HTTPError,ValueError,KeyError,TypeError):
        raise HTTPException(502,'Vision response unavailable or invalid')
    if not result.items: raise HTTPException(422,'No clothing detected. Try a closer photo.')
    cleanup()
    key=secrets.token_urlsafe(24)
    with lock:
        if len(cache)>=12: del cache[next(iter(cache))]
        cache[key]=(time.monotonic()+600,clean,result.items)
    timer=threading.Timer(601,cleanup)
    timer.daemon=True
    timer.start()
    return {'id':key,'items':result.items}

def provider(payload):
    endpoint=os.getenv('PRODUCT_SEARCH_URL','')
    if not endpoint.startswith('https://'): raise HTTPException(503,'No product search provider connected')
    token=os.getenv('PRODUCT_TOKEN','')
    r=httpx.post(endpoint,json=payload,headers={'Authorization':'Bearer '+token} if token else {},timeout=30)
    r.raise_for_status()
    return r.json()['products']

def product_id(url):
    u=urlsplit(url)
    if u.scheme!='https' or u.username or u.port not in (None,443): return None
    host=(u.hostname or '').removeprefix('www.')
    formats={'amazon.in':('Amazon',r'/(?:dp|gp/product)/([a-zA-Z0-9]{10})(?:/|$)'),
             'myntra.com':('Myntra',r'/([0-9]+)/buy/?$'),
             'flipkart.com':('Flipkart',r'/p/([a-zA-Z0-9_-]+)(?:/|$)')}
    if host not in formats:return None
    store,pattern=formats[host]
    m=re.search(pattern,u.path)
    if m:return store,store+'/'+m[1].lower()

def rank(rows,q):
    out=[]
    for p in rows[:500]:
        try:
            store,key=product_id(p['url'])
            score=float(p['visual'])
            price=int(p['price_paise'])
            image=p['image']
            if not isinstance(image,str) or not image.startswith('https://') or not urlsplit(image).hostname:continue
            if not 0<price<=999999999 or not (0.55 if q.similar else 0.75)<=score<=1:continue
            if p['type'].strip().casefold()!=q.type.strip().casefold():continue
            colour=p['colour'].strip()
            sizes=p.get('sizes') or []
            if not isinstance(sizes,list) or not p['name'].strip():continue
            value=0.8*score+0.15*(colour.casefold()==q.colour.strip().casefold())+0.05/(1+price/100000)
            out.append((value,dict(id=key,store=store,url=p['url'],image=image,name=p['name'],price_paise=price,colour=colour,sizes=[str(v) for v in sizes if str(v).strip()])))
        except (ValueError,KeyError,TypeError,AttributeError,OverflowError):continue
    ids=set(q.exclude)
    images=set()
    result=[]
    for _,p in sorted(out,key=lambda pair:-pair[0]):
        img=p['image'].split('?')[0]
        if p['id'] in ids or img in images:continue
        ids.add(p['id']);images.add(img);result.append(p)
    return result[:30]

@app.post('/looks/{key}/search')
def search(key:str,q:Query):
    cleanup()
    with lock: item=cache.get(key)
    if not item:raise HTTPException(410,'Photo expired. Upload again.')
    _,data,items=item
    if q.index>=len(items):raise HTTPException(422,'Choose a detected item')
    desc=items[q.index].model_dump()
    crop=None
    if not q.complement:
        with Image.open(io.BytesIO(data)) as im:
            rect=[round(v*size) for v,size in zip(desc['box'],im.size*2)]
            if rect[2]<=rect[0] or rect[3]<=rect[1]:raise HTTPException(422,'Region too small')
            crop=base64.b64encode(jpeg(im.crop(rect))).decode()
    else:desc['pattern']='any'
    desc.update(type=q.type.strip(),colour=q.colour.strip())
    try:
        rows=provider(dict(description=desc,crop_jpeg=crop,similar=q.similar,exclude=q.exclude,complement=q.complement))
        if not isinstance(rows,list):raise ValueError()
        return {'products':rank(rows,q)}
    except (httpx.HTTPError,ValueError,KeyError,TypeError):
        raise HTTPException(502,'Product provider unavailable')

@app.delete('/looks/{key}')
def remove(key:str):
    with lock:cache.pop(key,None)
    return {'removed':True}
