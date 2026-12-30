#!/usr/bin/env python3
"""把 nebula-blog 的技术文档发布到飞书知识库（wiki）。

接口写法复用 digital-products/wiki_publish.py（已验证可用）。

用法：
    python3 wiki_publish.py list
    python3 wiki_publish.py publish <md文件> [--parent <node_token>]
"""
import json, os, re, sys, urllib.request, urllib.error

CFG = json.load(open('/home/zk/.openclaw/openclaw.json'))
F = CFG['channels']['feishu']
SPACE_ID = '7724632218967575780'
NODES_FILE = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'nebula_nodes.json')
API = 'https://open.feishu.cn/open-apis'


def _req(url, payload=None, token=None, method='GET'):
    data = json.dumps(payload, ensure_ascii=False).encode() if payload is not None else None
    r = urllib.request.Request(url, data=data, method=method,
        headers={'Content-Type': 'application/json; charset=utf-8',
                 **({'Authorization': f'Bearer {token}'} if token else {})})
    try:
        return json.load(urllib.request.urlopen(r, timeout=60))
    except urllib.error.HTTPError as e:
        body = e.read().decode()
        try:
            return json.loads(body)
        except Exception:
            return {'_http': e.code, '_body': body[:300]}


def token():
    r = _req(f'{API}/auth/v3/tenant_access_token/internal',
             {'app_id': F['appId'], 'app_secret': F['appSecret']}, method='POST')
    return r['tenant_access_token']


T = token()


def load_nodes():
    if os.path.exists(NODES_FILE):
        return json.load(open(NODES_FILE))
    return {'root': None, 'kids': {}}


def save_nodes(n):
    json.dump(n, open(NODES_FILE, 'w'), ensure_ascii=False, indent=2)


def create_node(title, parent=''):
    r = _req(f'{API}/wiki/v2/spaces/{SPACE_ID}/nodes',
             {'obj_type': 'docx', 'node_type': 'origin',
              'parent_node_token': parent, 'title': title}, T, method='POST')
    if r.get('code') != 0:
        raise SystemExit(f'建节点失败 {title}: {r}')
    n = r['data']['node']
    return {'node_token': n['node_token'], 'obj_token': n['obj_token'],
            'url': n.get('url')}


# ---------- Markdown -> docx blocks ----------
def _runs(text):
    """解析 **粗体** 和 `行内代码`。"""
    runs = []
    for part in re.split(r'(\*\*[^*]+\*\*|`[^`]+`)', text):
        if not part:
            continue
        if part.startswith('**') and part.endswith('**'):
            runs.append({'text_run': {'content': part[2:-2],
                                      'text_element_style': {'bold': True}}})
        elif part.startswith('`') and part.endswith('`'):
            runs.append({'text_run': {'content': part[1:-1],
                                      'text_element_style': {'inline_code': True}}})
        else:
            runs.append({'text_run': {'content': part, 'text_element_style': {}}})
    return runs or [{'text_run': {'content': '', 'text_element_style': {}}}]


def _text_block(btype, text, key):
    return {'block_type': btype, key: {'elements': _runs(text), 'style': {}}}


def md_to_blocks(md):
    blocks, i = [], 0
    lines = md.split('\n')
    while i < len(lines):
        ln = lines[i]
        s = ln.strip()

        if s.startswith('```'):
            i += 1
            buf = []
            while i < len(lines) and not lines[i].strip().startswith('```'):
                buf.append(lines[i])
                i += 1
            i += 1
            blocks.append({'block_type': 14, 'code': {
                'elements': [{'text_run': {'content': '\n'.join(buf) + '\n',
                                           'text_element_style': {}}}],
                'style': {'language': 1, 'wrap': False}}})
            continue

        if not s:
            i += 1
            continue

        if s == '---':
            blocks.append({'block_type': 22, 'divider': {}})
        elif s.startswith('#### '):
            blocks.append(_text_block(6, s[5:], 'heading4'))
        elif s.startswith('### '):
            blocks.append(_text_block(5, s[4:], 'heading3'))
        elif s.startswith('## '):
            blocks.append(_text_block(4, s[3:], 'heading2'))
        elif s.startswith('# '):
            blocks.append(_text_block(3, s[2:], 'heading1'))
        elif re.match(r'^[-*] ', s):
            blocks.append(_text_block(12, s[2:], 'bullet'))
        elif re.match(r'^\d+[.)] ', s):
            blocks.append(_text_block(13, re.sub(r'^\d+[.)] ', '', s), 'ordered'))
        elif s.startswith('> '):
            blocks.append(_text_block(15, s[2:], 'quote'))
        else:
            blocks.append(_text_block(2, s, 'text'))
        i += 1
    return blocks


def write_doc(doc_id, md):
    blocks = md_to_blocks(md)
    for k in range(0, len(blocks), 50):
        chunk = blocks[k:k + 50]
        r = _req(f'{API}/docx/v1/documents/{doc_id}/blocks/{doc_id}/children',
                 {'children': chunk, 'index': k}, T, method='POST')
        if r.get('code') != 0:
            print(f'  写入片段 {k} 失败: {json.dumps(r, ensure_ascii=False)[:300]}')
            return False
        print(f'  写入 {k}-{k + len(chunk) - 1} 块 ok')
    return True


def clear_doc(doc_id):
    """删除文档里的所有块，为 update 做准备。"""
    # 先列出所有顶层块
    r = _req(f'{API}/docx/v1/documents/{doc_id}/blocks/{doc_id}/children?page_size=500',
             {}, T)
    if r.get('code') != 0:
        print(f'  列块失败: {r}')
        return False
    items = r.get('data', {}).get('items', [])
    block_ids = [b['block_id'] for b in items]
    if not block_ids:
        return True
    # 批量删除：用 start_index/end_index（块在父节点中的位置）
    # 每次删 50 个，删完后后面的块会前移，所以每次都从 0 开始删
    total = len(block_ids)
    deleted = 0
    while deleted < total:
        count = min(50, total - deleted)
        r = _req(f'{API}/docx/v1/documents/{doc_id}/blocks/{doc_id}/children/batch_delete',
                 {'start_index': 0, 'end_index': count}, T, method='DELETE')
        if r.get('code') != 0:
            print(f'  删除失败: {r}')
            return False
        deleted += count
    print(f'  已清空 {total} 块')
    return True
    print(f'  已清空 {len(block_ids)} 块')
    return True


def update(md_path):
    """更新已发布的文档：清空旧内容，写入新内容。"""
    title = os.path.basename(md_path).replace('.md', '')
    md = open(md_path).read()
    nodes = load_nodes()
    if title not in nodes['kids']:
        print(f'未发布过: {title}，请先 publish')
        return None
    n = nodes['kids'][title]
    if not clear_doc(n['obj_token']):
        print(f'❌ {title} 清空失败')
        return n
    if write_doc(n['obj_token'], md):
        print(f'✅ 已更新 {title}\n   {n["url"]}')
    else:
        print(f'❌ {title} 写入失败')
    return n


def publish(md_path, parent=''):
    title = os.path.basename(md_path).replace('.md', '')
    md = open(md_path).read()
    nodes = load_nodes()
    if title in nodes['kids']:
        print(f'已存在，跳过: {title} -> {nodes["kids"][title]["url"]}')
        return nodes['kids'][title]
    n = create_node(title, parent)
    if write_doc(n['obj_token'], md):
        nodes['kids'][title] = n
        save_nodes(nodes)
        print(f'✅ {title}\n   {n["url"]}')
        return n
    print(f'❌ {title} 节点已建但写入失败: {n["url"]}')
    return n


if __name__ == '__main__':
    cmd = sys.argv[1] if len(sys.argv) > 1 else 'list'
    if cmd == 'list':
        nodes = load_nodes()
        for k, v in nodes['kids'].items():
            print(f'{k}\n  {v["url"]}')
    elif cmd == 'publish':
        md_path = sys.argv[2]
        parent = ''
        if '--parent' in sys.argv:
            parent = sys.argv[sys.argv.index('--parent') + 1]
        publish(md_path, parent)
    elif cmd == 'update':
        md_path = sys.argv[2]
        update(md_path)
    else:
        print(__doc__)
