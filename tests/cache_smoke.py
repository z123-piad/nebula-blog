"""Use the disposable rehearsal server at 18089 only."""
import os
from uuid import uuid4
import trash_smoke as api

api.token = api.request('/auth/login', 'POST', {'username':'admin','password':os.environ['NEBULA_TEST_PASSWORD']})['token']

def stats():
    return api.request('/admin/cache')

if __name__ == '__main__':
    assert stats()['connected']
    before = api.request('/categories')
    slug='temporary-'+uuid4().hex[:12]
    row=api.request('/admin/categories','POST',dict(name=slug,slug=slug),201)
    try:
        assert row['id'] in [r['id'] for r in api.request('/categories')]
        print('category creation invalidated')
    finally:
        api.request('/admin/categories/'+str(row['id']),'DELETE',status=204)
    assert before==api.request('/categories')
    print('category deletion invalidated')
    start=stats()['hits']
    assert before==api.request('/categories') and stats()['hits']>start
    challenge=api.request('/auth/challenge')
    assert challenge['expiresIn']==120
    print('cache hit and challenge TTL OK')
