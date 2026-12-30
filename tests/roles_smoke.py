"""Run on rehearsal only. The test restores the original fixture role in finally."""
import trash_smoke as api
from draft_smoke import login

login('alice','NB_READER')
reader=api.token
me=api.request('/auth/me')['user']
assert me['role']=='USER'
login('admin','NEBULA_TEST_PASSWORD')
admin=api.token
path='/admin/users/'+str(me['id'])+'/role'
def assign(role):
    api.token=admin
    assert api.request(path,'PUT',{'role':role})['role']==role
    api.token=reader
    assert api.request('/auth/me')['user']['role']==role
try:
    assign('EDITOR')
    api.request('/admin/articles')
    api.request('/me/articles/hello-nebula-blog')
    api.request('/admin/comments',status=403)
    api.request('/admin/users',status=403)
    api.request('/admin/audit',status=403)
    assign('MODERATOR')
    api.request('/admin/comments')
    api.request('/admin/articles',status=403)
    api.request('/me/articles/hello-nebula-blog',status=403)
finally:
    assign('USER')
api.request('/admin/comments',status=403)
api.token=admin
rows=api.request('/admin/audit')
assert rows[0]['target']=='/api'+path and rows[0]['outcome']==200
print('Role and audit checks passed')
