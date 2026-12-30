"""Exercise only the disposable PostgreSQL rehearsal service at 18089."""
import json
from uuid import uuid4
from urllib.request import Request,urlopen
from draft_smoke import login
import trash_smoke as api

login('alice','NB_READER')
reader=api.token
recipient=api.request('/auth/me')['user']['id']
api.request('/admin/monitor',status=403)
login('admin','NEBULA_TEST_PASSWORD')
print('metrics',api.request('/admin/monitor'))
rows=[]
def batch(status,ids,expected=200):
    return api.request('/admin/articles/batch/status','PUT',dict(ids=ids,status=status),expected)
try:
    for _ in range(2):
        slug='bulk-'+uuid4().hex[:10]
        rows.append(api.request('/articles','POST',dict(slug=slug,title=slug,content='bulk test',status='DRAFT'),201))
    ids=[r['id'] for r in rows]
    batch('PUBLISHED',ids+[99999999],400)
    for row in rows:api.request('/articles/'+row['slug'],status=404)
    assert batch('PUBLISHED',ids)==2
    assert batch('PUBLISHED',ids)==0
    for row in rows:assert api.request('/articles/'+row['slug'])['status']=='PUBLISHED'
    assert batch('DRAFT',ids)==2
    for row in rows:api.request('/articles/'+row['slug'],status=404)
    print('batch rollback, publish and withdraw OK')
finally:
    for row in rows:
        api.request('/articles/'+row['slug'],'DELETE',status=204)
        api.request('/admin/trash/'+row['slug'],'DELETE',status=204)

def event(response):
    for line in response:
        if line.startswith(b'data:'):return json.loads(line[5:])
    raise RuntimeError('No event')
with urlopen(Request(api.base+'/me/inbox/events',headers={'Authorization':'Bearer '+reader,'Accept':'text/event-stream'}),timeout=15) as response:
    start=event(response)
    api.request('/admin/users/'+str(recipient)+'/message','POST',{'body':'演练：消息刷新'})
    assert event(response)['unread']==start['unread']+1
    print('live inbox event OK')
