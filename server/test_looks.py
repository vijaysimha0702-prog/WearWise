import base64, io, unittest
from unittest.mock import patch
from fastapi.testclient import TestClient
import looks as api
from PIL import Image

class SearchTests(unittest.TestCase):
    def setUp(self):
        key='test-only-'+'x'*24
        env=patch.dict(api.os.environ,LOOK_TOKEN=key,PRODUCT_SEARCH_URL='',VISION_MODEL='')
        env.start()
        self.addCleanup(env.stop)
        self.client=TestClient(api.app,headers={'Authorization':'Bearer '+key})
        self.jpeg=api.jpeg(Image.new('RGB',(200,300),'blue'))
        self.item=dict(type='blouse',colour='black',pattern='plain',audience='unisex',box=[0,.1,.5,.5])
        self.q=dict(index=0,type='shirt',colour='navy')
        self.row=dict(type='shirt',colour='navy',visual=.92,name='Sample',
                      image='https://example.org/item.jpg',price_paise=90000,
                      url='https://www.myntra.com/shirt/123/buy',sizes=['L'])

    def upload(self):
        with patch.object(api,'detect',return_value=api.Detection(items=[self.item])):
            r=self.client.post('/looks',content=self.jpeg)
        self.assertEqual(r.status_code,200)
        return '/looks/'+r.json()['id']

    def test_access_and_invalid_input(self):
        self.assertEqual(TestClient(api.app).post('/looks',content=self.jpeg).status_code,401)
        self.assertEqual(self.client.post('/looks',content=b'bad').status_code,400)
        self.assertEqual(self.client.post('/looks',content=self.jpeg).status_code,503)
        with self.assertRaises(ValueError):api.Item(**dict(self.item,box=[.5,0,.2,.8]))

    def test_crop_edit_delete(self):
        path=self.upload()
        self.assertEqual(self.client.post(path+'/search',json=self.q).status_code,503)
        with patch.object(api,'provider',return_value=[self.row]) as mock:
            r=self.client.post(path+'/search',json=self.q)
            payload=mock.call_args.args[0]
            self.assertEqual(Image.open(io.BytesIO(base64.b64decode(payload['crop_jpeg']))).size,(100,120))
            self.assertEqual(payload['description']['type'],'shirt')
            self.assertEqual(payload['description']['colour'],'navy')
            self.assertEqual(r.json()['products'][0]['sizes'],['L'])
            self.client.post(path+'/search',json=dict(self.q,complement=True))
            self.assertIsNone(mock.call_args.args[0]['crop_jpeg'])
        self.assertEqual(self.client.delete(path).status_code,200)
        self.assertEqual(self.client.post(path+'/search',json=self.q).status_code,410)

    def test_dedup_and_filters(self):
        q=api.Query(**self.q)
        other=dict(self.row,url='https://amazon.in/dp/0123456789',image='https://example.org/2',sizes=None)
        for change in [dict(type='pants'),dict(url='https://amazon.in.example.org/dp/0123456789'),
                       dict(visual=.5),dict(image=self.row['image']+'?ref=2'),dict(price_paise=0)]:
            self.assertEqual(len(api.rank([self.row,{**other,**change},self.row],q)),1)
        result=api.rank([dict(other,price_paise=99999),self.row],q)
        self.assertEqual([p['store'] for p in result],['Myntra','Amazon'])
        self.assertEqual(result[1]['sizes'],[])
        q.exclude=['Myntra/123']
        self.assertEqual(api.rank([self.row,dict(other,visual=.6)],q),[])
        q.similar=True
        self.assertEqual(len(api.rank([self.row,dict(other,visual=.6)],q)),1)


    def test_research(self):
        url=self.row['url']
        self.assertEqual(self.client.post('/research',json={'url':'https://other.example/a'}).status_code,422)
        self.assertEqual(self.client.post('/research',json={'url':url}).status_code,503)
        offer=dict(url=url,variant_id='navy-M',price_paise=90000,in_stock=True)
        data=dict(product_id='Myntra/123',variant_id='navy-M',reviews=['fits well','shrinks','shrinks'],
                  offers=[offer,dict(offer,price_paise=91000),dict(offer,in_stock=False,price_paise=1),
                          dict(offer,variant_id='navy-S',price_paise=2),dict(offer,url='https://amazon.in/dp/0123456789',price_paise=80000)])
        def reply(body):
            return api.httpx.Response(200,request=api.httpx.Request('POST','https://fixture.example'),json=body)
        ai=reply({'response':'{"positives":[0,29],"concerns":[1]}'})
        with patch.dict(api.os.environ,PRODUCT_RESEARCH_URL='https://fixture.example',REVIEW_MODEL='fixture'),patch.object(api.httpx,'post',side_effect=[reply(data),ai,ai]) as mock:
            res=self.client.post('/research',json={'url':url+'?tag=remove'}).json()
            self.assertEqual(mock.call_args_list[0].kwargs['json'],{'product_id':'Myntra/123'})
            self.assertEqual([p['price_paise'] for p in res['offers']],[80000,90000])
            self.assertEqual(res['highlights'],{'positives':['fits well'],'concerns':['shrinks']})
            pasted=self.client.post('/research',json={'url':url,'reviews':['good','bad']}).json()
            self.assertEqual(pasted['offers'],[])
            self.assertEqual(pasted['highlights']['concerns'],['bad'])
            self.assertEqual(mock.call_count,3)

    def test_compare(self):
        source=dict(self.row,brand='Acme',style_code='WW1',size='M')
        offer=dict(source,url='https://amazon.in/dp/0123456789',in_stock=True)
        other=dict(offer,url='https://www.flipkart.com/tee/p/itm333',style_code='ww2')
        data=dict(product_id='Myntra/123',product=source)
        with patch.dict(api.os.environ,PRODUCT_RESEARCH_URL='https://fixture.example',PRODUCT_SEARCH_URL='https://fixture.example'),patch.object(api.pool,'submit') as submit:
            r=self.client.post('/compare',json={'url':source['url']})
            self.assertEqual(r.status_code,202)
            path='/compare/'+r.json()['id']
            self.assertEqual(self.client.get(path).json()['status'],'pending')
            self.assertEqual(TestClient(api.app).get(path).status_code,401)
            with patch.object(api.httpx,'post',return_value=api.httpx.Response(200,request=api.httpx.Request('POST','https://fixture.example'),json=data)),patch.object(api,'provider',return_value=[other,offer,offer,dict(offer,visual=.4)]):
                fn,*args=submit.call_args.args
                fn(*args)
            result=TestClient(api.app).get(path,headers={'Authorization':'Bearer '+r.json()['ticket']}).json()
            self.assertEqual(result['status'],'ready')
            self.assertEqual([x['store'] for x in result['same']],['Amazon'])
            self.assertEqual([x['store'] for x in result['similar']],['Flipkart'])
            for change in [dict(size='L'),dict(brand=''),dict(colour='green'),dict(style_code='')]:
                self.assertFalse(api.group(source,[{**offer,**change}])['same'])

    def test_catalog(self):
        body=dict(type='shirt',colour='navy')
        attrs=dict(title='Navy shirt',sellingPrice=dict(amount=749.50,currency='INR'),inStock=True,
            productUrl='http://dl.flipkart.com/dl/navy/p/itm12?pid=abc',color='navy',size='M',
            imageUrls={'400x400':'https://img.flixcart.com/shirt.jpg'})
        response=api.httpx.Response(200,request=api.httpx.Request('GET','https://fixture.example'),
            json={'productInfoList':[{'productBaseInfo':{'productAttributes':attrs}}]*2})
        with patch.dict(api.os.environ,FLIPKART_ID='test',FLIPKART_TOKEN='test',PRODUCT_SEARCH_URL='https://fixture.example'),patch.object(api.httpx,'get',return_value=response) as get,patch.object(api,'provider',return_value=[self.row]):
            rows=self.client.post('/catalog',json=body).json()['products']
            self.assertEqual(len(rows),2)
            self.assertEqual(rows[1]['price_paise'],74950)
            self.assertEqual(rows[1]['sizes'],['M'])
            self.assertTrue(rows[1]['keyword'])
            self.assertEqual(get.call_args.kwargs['params']['query'],'navy shirt')
            self.assertEqual(self.client.post('/catalog',json=dict(body,anchor=self.row['url'],exclude=['Flipkart/itm12'])).json()['products'],[])
            get.side_effect=api.httpx.ConnectError('offline')
            result=self.client.post('/catalog',json=body).json()
            self.assertEqual(result['unavailable'],['Flipkart'])
            self.assertEqual(len(result['products']),1)

    def test_product_details(self):
        p=dict(self.row,price_paise=101100,mrp_paise=399900,offer_paise=91000,offer_terms='Eligible card only',
               sizes=['30','32'],stock={'30':9,'32':0,'34':-1},images=['https://example.org/front','file:///bad'],size_chart='Waist in inches')
        q=api.Query(index=0,type=p['type'],colour=p['colour'])
        r=api.rank([p],q)[0]
        self.assertEqual(r['stock'],{'30':9,'32':0})
        self.assertEqual(r['images'],['https://example.org/front'])
        self.assertEqual(r['mrp_paise']-r['price_paise'],298800)
        self.assertEqual(r['price_paise']-r['offer_paise'],10100)
        self.assertNotIn('offer_paise',api.details(dict(p,offer_terms=''),101100))
        self.assertNotIn('mrp_paise',api.details(dict(p,mrp_paise=90000),101100))
        self.assertFalse(api.rank([dict(p,in_stock=False)],q))

if __name__=='__main__':unittest.main()
