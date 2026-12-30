"""Disposable server only. Start with the migrated fixtures on port 18089."""
from datetime import datetime, timezone, timedelta
from time import sleep
from uuid import uuid4
import trash_smoke as t
from draft_smoke import login

slug='schedule-'+uuid4().hex[:10]
a='/articles/'+slug
c=a+'/comments'
login('admin','NEBULA_TEST_PASSWORD')
admin=t.token
payload=dict(title='第一版',slug=slug,content='临时正文',status='DRAFT',tags='stage-test',pinned=True)
t.request('/articles','POST',payload,201)
payload.update(title='第二版',scheduledAt=(datetime.now(timezone.utc)+timedelta(seconds=5)).isoformat())
t.request(a,'PUT',payload)
assert t.request('/me'+a+'/history')[0]['title']=='第一版'
t.request(a,status=404)
assert len(t.request('/articles?tag=stage-test')['content'])==0
for i in range(45):
    if t.request('/articles?tag=stage-test')['totalElements']:break
    sleep(1)
assert t.request('/articles')['content'][0]['slug']==slug
assert t.request(a)['scheduledAt'] is None
login('alice','NB_READER')
comment=t.request(c,'POST',dict(content='审核测试'),201)
assert comment['review']=='PENDING' and t.request(c)==[]
t.token=admin
path='/admin/comments/'+str(comment['id'])+'/review?status='
assert t.request('/admin/comments')['content'][0]['review']=='PENDING'
t.request(path+'APPROVED','PUT',status=204)
assert t.request(c)[0]['content']=='审核测试'
t.request(path+'REJECTED','PUT',status=204)
assert t.request(c)==[]
t.request(a,'DELETE',status=204)
t.request('/admin/trash/'+slug,'DELETE',status=204)
print('schedule, history, pin, moderation OK')
