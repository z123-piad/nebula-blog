"""Use only with the disposable local rehearsal database on 18089."""
from uuid import uuid4
import trash_smoke as api
from draft_smoke import login

login('admin','NEBULA_TEST_PASSWORD')
admin=api.token
login('alice','NB_READER')
reader=api.token
me=api.request('/auth/me')['user']['id']
slug='community-'+uuid4().hex[:10]
article='/articles/'+slug
api.token=admin
api.request('/articles','POST',dict(slug=slug,title=slug,content='test',status='PUBLISHED'),201)
def activity(kind,active=True):
    return api.request('/me/activity/'+kind+'/'+slug+'?active='+str(active).lower(),'PUT')
def inbox():return api.request('/me/inbox')['items']
try:
    api.token=reader
    assert activity('like')['likes']==activity('like')['likes']==1
    assert activity('favorite')['favorite']
    assert not api.request('/me/history-enabled')
    activity('history'); assert not api.request('/me/activity/history')
    api.request('/me/history-enabled?enabled=true','PUT');activity('history');activity('history')
    assert len(api.request('/me/activity/history'))==1
    api.request('/me/history-enabled?enabled=false','PUT');assert not api.request('/me/activity/history')
    c=api.request(article+'/comments','POST',{'content':'pending'},201)
    api.token=None
    assert api.request(article+'/activity')=={'liked':False,'likes':1,'favorite':False}
    api.token=admin
    assert not api.request('/me/activity/favorite') and not any(r['slug']==slug for r in inbox())
    api.request('/admin/comments/'+str(c['id'])+'/review?status=APPROVED','PUT',status=204)
    assert inbox()[0]['slug']==slug
    api.request(article+'/comments','POST',{'content':'reply','parentId':c['id']},201)
    assert api.request('/admin/users/'+str(me)+'/message','POST',{'body':slug})==1
    api.token=reader
    rows=inbox();assert [r['kind'] for r in rows[:3]]==['site','comment','review']
    path='/me/inbox/read?id='+str(rows[0]['id'])
    api.token=admin;assert api.request(path,'PUT')==0
    api.token=reader;assert api.request(path,'PUT')==1
    assert activity('like',False)['likes']==0
    api.token=admin;api.request(article,'DELETE',status=204)
    api.token=reader;assert not api.request('/me/activity/favorite')
    api.token=admin;api.request('/admin/trash/'+slug+'/restore','POST',status=204)
    api.token=reader;assert api.request('/me/activity/favorite')[0]['slug']==slug
    print('activity, privacy, history, moderation, inbox, soft delete and restore passed')
finally:
    api.token=admin
    if api.request('/admin/articles/'+slug):api.request(article,'DELETE',status=204)
    api.request('/admin/trash/'+slug,'DELETE',status=204)
