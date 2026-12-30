"""Run on an isolated persistent copy. Use create, restart the server, then verify."""
import os
import sys
import trash_smoke as api

slug = 'draft-restart-check'
path = '/articles/' + slug
payload = dict(slug=slug, title='草稿持久化测试', content='修改后的草稿', status='DRAFT')


def login(username, key):
    api.token = None
    api.token = api.request('/auth/login', 'POST', {'username':username, 'password':os.environ[key]})['token']


if __name__ == '__main__':
    login('alice', 'NB_READER')
    if sys.argv[1] == 'create':
        api.request('/articles', 'POST', dict(payload, content='首次保存'), 201)
        api.request(path, 'PUT', payload)
    else:
        assert sys.argv[1] == 'verify'
    assert api.request('/me' + path)['content'] == payload['content']
    api.request(path, status=404)
    login('admin', 'NEBULA_TEST_PASSWORD')
    assert api.request('/me' + path)['status'] == 'DRAFT'
    assert api.request('/admin/users')['totalElements'] == 4
    if sys.argv[1] == 'verify':
        api.request(path, 'DELETE', status=204)
        api.request('/admin/trash/' + slug, 'DELETE', status=204)
    print('draft check passed', sys.argv[1])
