import os,json,urllib.request as u,urllib.error as e
url='http://127.0.0.1:3116'
token=''
def call(path,method='GET',data=None,ctype='application/json',status=200):
 h={'Content-Type':ctype}
 if token:h['Authorization']='Bearer '+token
 if isinstance(data,dict):data=json.dumps(data).encode()
 try:r=u.urlopen(u.Request(url+path,data,h,method=method),timeout=12)
 except e.HTTPError as err:r=err
 raw=r.read();print(method,path,r.status);assert r.status==status,(r.status,raw[:110]);return raw
call('/console-data/traffic',status=401)
for name,key in [('alice','NB_READER'),('admin','NEBULA_TEST_PASSWORD')]:
 token=json.loads(call('/api/auth/login','POST',{'username':name,'password':os.environ[key]}))['token']
 call('/console-data/traffic',status=403 if name=='alice' else 200)
from pathlib import Path
from uuid import uuid4
raw=Path('apps/web/public/nebula-192.png').read_bytes()

def upload(data,status):
    boundary=uuid4().hex
    body=(f'--{boundary}\r\nContent-Disposition: form-data; name="file"; filename="sample.png"\r\nContent-Type: image/png\r\n\r\n').encode()+data+f'\r\n--{boundary}--\r\n'.encode()
    return call('/console-data/media','POST',body,'multipart/form-data; boundary='+boundary,status)

upload(b'not an image',415)
item=json.loads(upload(raw,200))
assert item['storage']=='MinIO'
assert json.loads(call('/console-data/media'))[0]==item
image=call('/site-media/'+item['id'])
assert image.startswith(b'\x89PNG') and len(image)==item['size']
print('Object roundtrip OK')
