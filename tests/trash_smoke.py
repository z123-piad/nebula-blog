"""Run only against a disposable local Nebula server with development fixtures."""
import json
import uuid
from urllib.request import Request, urlopen
from urllib.error import HTTPError

base = 'http://127.0.0.1:18089/api'
token = None


def request(path, method='GET', data=None, status=200):
    headers = {'Content-Type': 'application/json'}
    if token:
        headers['Authorization'] = 'Bearer ' + token
    body = json.dumps(data).encode() if data is not None else None
    try:
        response = urlopen(Request(base + path, body, headers, method=method), timeout=10)
    except HTTPError as error:
        response = error
    with response:
        assert response.status == status, (method, path, response.status, status)
        return json.loads(response.read() or b'null') if status < 400 else None


def metrics():
    dashboard = request('/admin/dashboard')
    return (dashboard['articleCount'], dashboard['publishedCount'], dashboard['draftCount'],
            dashboard['commentCount'], request('/categories')[0]['articleCount'],
            request('/admin/articles')['totalElements'])


if __name__ == '__main__':
    from os import environ
    request('/admin/trash', status=401)
    token = request('/auth/login', 'POST', {'username': 'admin', 'password': environ['NEBULA_TEST_PASSWORD']})['token']
    slug = 'trash-' + uuid.uuid4().hex
    article = '/articles/' + slug
    trash = '/admin/trash/' + slug
    initial = metrics()
    payload = dict(slug=slug, title=slug, content='临时测试文章', tags=slug,
                   categoryId=request('/categories')[0]['id'], status='PUBLISHED')
    request('/articles', 'POST', payload, 201)
    request(article + '/comments', 'POST', {'content': slug}, 201)
    active = metrics()
    assert tuple(a-b for a, b in zip(active, initial)) == (1, 1, 0, 1, 1, 1)
    request('/admin' + article, 'DELETE', status=204)
    request(article, status=404)
    assert metrics() == initial
    assert slug not in request('/tags')
    assert slug not in str(request('/admin/dashboard'))
    assert request('/admin/trash')['content'][0]['slug'] == slug
    request('/articles', 'POST', payload, 409)
    request(trash + '/restore', 'POST', status=204)
    assert request(article + '/comments')[0]['content'] == slug
    assert metrics() == active
    request(article, 'DELETE', status=204)
    request(trash, 'DELETE', status=204)
    request(trash + '/restore', 'POST', status=404)
    assert metrics() == initial
    print('Trash lifecycle passed')
