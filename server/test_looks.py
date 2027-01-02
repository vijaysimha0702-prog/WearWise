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

if __name__=='__main__':unittest.main()
