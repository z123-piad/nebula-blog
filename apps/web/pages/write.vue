<template>
  <div class="page">
    <h1>{{ isEditing ? '编辑文章' : '写文章' }}</h1>
    <p class="lead">
      {{ isEditing ? `正在修改：/${editingSlug}` : '支持 Markdown 语法' }}
    </p>

    <div v-if="loadingArticle" class="state">正在加载正文…</div>
    <div v-else-if="isEditing && !originalSlug" class="notice error">{{errorMsg || '文章暂不可用'}} <NuxtLink to="/me">返回个人中心</NuxtLink></div>
    <div v-if="recovery" class="recovery">
      <strong>发现本机未提交的修改</strong>
      <p>{{recovery.form.title || '未命名'}} · {{new Date(recovery.saved).toLocaleString('zh-CN')}} · {{recovery.form.content.length}} 字</p>
      <p v-if="recovery.base !== serverVersion">服务器文章已更新，请先核对两个版本。</p>
      <details><summary>预览本地正文</summary><pre>{{recovery.form.content}}</pre></details>
      <button class="btn btn-primary" @click="recover">恢复本地修改</button>
      <button class="btn" @click="discard">放弃本地副本</button>
    </div>
    <p v-if="storageWarning" role="alert">{{storageWarning}}</p>
    <form v-if="ready" class="editor" @submit.prevent="onSubmit()">
      <fieldset :disabled="submitting || !!recovery" style="border:0;padding:0;margin:0;min-width:0;display:grid;gap:16px">
      <!-- 标题 -->
      <label class="field">
        <span class="form-label">标题 *</span>
        <input
          v-model="form.title"
          type="text"
          class="form-input"
          placeholder="给文章起个标题"
          required
          maxlength="200"
        />
      </label>

      <!-- slug -->
      <label class="field">
        <span class="form-label">URL 标识（slug）</span>
        <input
          v-model="form.slug"
          type="text"
          class="form-input"
          placeholder="留空则自动生成"
          maxlength="200"
          :disabled="isEditing"
        />
        <span class="form-hint">
          {{
            isEditing
              ? '编辑时不能改 slug —— 改了文章地址就变了，外链会失效'
              : '用于地址栏，只能包含小写字母、数字和连字符。'
          }}
          <button v-if="!isEditing" type="button" class="link" @click="generateSlug">
            自动生成
          </button>
        </span>
      </label>

      <!-- 摘要 -->
      <label class="field">
        <span class="form-label">摘要</span>
        <textarea
          v-model="form.summary"
          class="form-input textarea"
          rows="2"
          placeholder="一句话介绍这篇文章，列表页会显示"
          maxlength="500"
        />
        <span class="form-hint">{{ form.summary.length }}/500</span>
      </label>

      <label class="field"><span class="form-label">分类</span><select class="form-input" v-model="form.categoryId"><option :value="null">未分类</option><option v-for="c in categories" :key="c.id" :value="c.id">{{c.name}}</option></select></label>
      <!-- 标签 -->
      <label class="field">
        <span class="form-label">标签</span>
        <input
          v-model="form.tags"
          type="text"
          class="form-input"
          placeholder="用逗号分隔，如：java,spring,后端"
          maxlength="300"
        />
      </label>

      <div class="publish-options">
        <label><input type="checkbox" v-model="form.pinned"> 首页置顶</label>
        <label v-if="user?.role==='ADMIN' || user?.role==='EDITOR'">封面
          <select class="form-input" v-model="form.cover"><option value="">无封面</option><option v-for="f in images" :key="f.id" :value="'/site-media/'+f.id">{{f.name}}</option></select>
          <NuxtLink to="/admin/media" target="_blank">上传图片</NuxtLink> · <button type="button" class="link" @click="loadImages">刷新</button>
        </label>
        <img v-if="form.cover" :src="form.cover" alt="封面预览" width="120">
        <label>定时发布（本机时间）<input type="datetime-local" v-model="form.schedule" class="form-input"></label>
        <button v-if="form.schedule" type="button" class="btn" @click="form.schedule=''">取消定时</button>
      </div>
      <details v-if="isEditing" @toggle="loadHistory">
        <summary>版本历史 · 最近 30 次编辑</summary>
        <p v-if="!history.length">暂无历史版本</p>
        <details v-for="rev in history" :key="rev.id"><summary>{{new Date(rev.savedAt).toLocaleString('zh-CN')}} · {{rev.title}}</summary>
          <pre class="old-text">{{rev.content}}</pre><button class="btn" type="button" @click="applyRevision(rev)">载入编辑器，保存后生效</button>
        </details>
      </details>
      <!-- 正文 -->
      <div class="field">
        <span class="form-label">正文 *（Markdown） · {{ form.content.length }} 字 · 约 {{Math.max(1,Math.ceil(form.content.length/400))}} 分钟</span>
        <div class="format-tools"><button v-for="tool in tools" :key="tool[0]" type="button" class="btn btn-sm" @click="insert(tool)">{{tool[0]}}</button></div>
        <div class="editor-split">
          <textarea
            ref="bodyEditor" v-model="form.content"
            class="form-input textarea code"
            rows="16"
            placeholder="在这里写 Markdown…"
            required
          />
          <div class="preview">
            <div class="preview-title">预览</div>
            <!-- eslint-disable-next-line vue/no-v-html -->
            <div class="prose" v-html="previewHtml" />
          </div>
        </div>
      </div>

      <!-- 状态 -->
      <label class="field field-inline">
        <span class="form-label">状态</span>
        <span v-if="form.schedule">保存后作为草稿，到时自动发布</span><select v-else v-model="form.status" class="form-input form-select">
          <option value="DRAFT">草稿（不对前台展示）</option>
          <option value="PUBLISHED">发布</option>
        </select>
      </label>

      <!-- 错误提示 -->
      <div v-if="errorMsg" class="notice error">
        {{ errorMsg }}
      </div>

      <!-- 成功提示 -->
      <div v-if="successMsg" class="notice success">
        {{ successMsg }}
      </div>

      <div class="actions">
        <button type="submit" class="btn btn-primary" :disabled="submitting">
          {{
            submitting
              ? '提交中…'
              : form.schedule ? '保存定时发布' : isEditing
                ? '保存修改'
                : '提交'
          }}
        </button>
        <button
          v-if="!form.schedule && (!isEditing || serverDraft)"
          type="button"
          class="btn"
          :disabled="submitting"
          @click="saveDraft"
        >
          仅存草稿
        </button>
        <NuxtLink :to="isEditing ? backTo : '/'" class="btn btn-ghost">
          {{ isEditing ? '返回列表' : '取消' }}
        </NuxtLink>
        <span v-if="draftSavedAt" class="muted small draft-hint">
          本机副本 {{ draftSavedAt }}
        </span>
      </div>
      </fieldset>
    </form>
  </div>
</template>

<script setup lang="ts">
import { renderMarkdown } from '~/composables/useMarkdown'
import { articlesApi } from '~/composables/useApi'

useHead({ title: '写文章' })

// 写文章需要登录。路由中间件在页面渲染前拦截，
// 比在模板里 v-if 隐藏按钮更可靠 —— 直接改 URL 也进不来。
definePageMeta({ middleware: 'auth', key: route => route.fullPath })

const router = useRouter()
const route = useRoute()

/**
 * 编辑模式：URL 带 ?slug=xxx 时进入。
 *
 * <p>为什么用 query 参数而不是 /write/[slug] 子路由：
 * 写文章和编辑文章是同一个表单、同一套逻辑，
 * 拆成两个页面意味着以后改表单要改两处。
 * 用一个布尔量切换就够了。
 */
const editingSlug = computed(() =>
  typeof route.query.slug === 'string' ? route.query.slug : ''
)
const isEditing = computed(() => !!editingSlug.value)
/** 正在编辑的文章的原始 slug —— 提交时用它定位，不用 form.slug */
const originalSlug = ref('')
const loadingArticle = ref(false)

const form = reactive({
  title: '',
  cover: '', pinned: false, schedule: '',
  slug: '',
  summary: '',
  tags: '',
  categoryId: null as number | null,
  content: '',
  status: 'DRAFT' as 'DRAFT' | 'PUBLISHED'
})

const images=ref<{id:string,name:string}[]>([])
const bodyEditor=ref<HTMLTextAreaElement>()
const tools: [string,string,string][]=[['加粗','**','**'],['斜体','*','*'],['删除线','~~','~~'],['H1','# ',''],['H2','## ',''],['H3','### ',''],['引用','> ',''],['列表','- ',''],['代码','`','`'],['代码块','```\n','\n```'],['链接','[','](https://)'],['图片','![','](/site-media/)']]
async function insert([label,start,end]:[string,string,string]) {
  const field=bodyEditor.value
  if (!field) return
  const a=field.selectionStart, b=field.selectionEnd, text=field.value.slice(a,b)||label
  form.content=field.value.slice(0,a)+start+text+end+field.value.slice(b)
  await nextTick();field.focus();field.setSelectionRange(a+start.length,a+start.length+text.length)
}
type Version={id:number,savedAt:string,title:string,summary:string|null,content:string,tags:string|null,categoryId:number|null,pinned:boolean,cover:string|null}
const history=ref<Version[]>([])
async function loadHistory(){
  if(!originalSlug.value)return
  try{history.value=await request<Version[]>(`/api/me/articles/${encodeURIComponent(originalSlug.value)}/history`)}catch{errorMsg.value='版本历史加载失败'}
}
function applyRevision(r:Version){
  if(!confirm('用所选版本替换编辑器中的内容？未保存的修改会被替换。'))return
  Object.assign(form,{title:r.title,summary:r.summary||'',content:r.content,tags:r.tags||'',categoryId:r.categoryId,pinned:r.pinned,cover:r.cover||''})
}
async function loadImages(){
  if(user.value?.role!=='ADMIN' && user.value?.role!=='EDITOR')return
  try{images.value=await request('/console-data/media')}catch{errorMsg.value='媒体列表读取失败'}
}
function localTime(iso?:string|null){
  if(!iso)return ''
  const d=new Date(iso);return new Date(d.getTime()-d.getTimezoneOffset()*60000).toISOString().slice(0,16)
}
const submitting = ref(false)
const errorMsg = ref('')
const successMsg = ref('')
const draftSavedAt = ref('')

const { user } = useAuth()
const backTo = route.path.startsWith('/admin/') ? '/admin/articles' : '/me'
const ready = ref(false)
const serverDraft = ref(false)
const serverVersion = ref('')
const storageWarning = ref('')
const categories = ref<import('~/types/category').Category[]>([])
type Draft = { form: typeof form, base: string, saved: number }
const recovery = ref<Draft | null>(null)
let key = ''
let baseline = ''
let stored: string | null = null
let timer: ReturnType<typeof setTimeout> | undefined
let closed = false

// Freeze the account and route for this editor instance, including during navigation.
function saveLocal() {
  clearTimeout(timer)
  if (!key || !ready.value || recovery.value || closed) return
  try {
    if (localStorage.getItem(key) !== stored) {
      storageWarning.value = '另一页面已改变本地副本，自动保存已暂停。请复制正文后再刷新。'
      return
    }
    if (JSON.stringify(form) === baseline) {
      if (stored) localStorage.removeItem(key)
      stored = null
      draftSavedAt.value = ''
      return
    }
    const saved = Date.now()
    const raw = JSON.stringify({ form, base: serverVersion.value, saved })
    localStorage.setItem(key, raw)
    stored = raw
    draftSavedAt.value = new Date(saved).toLocaleTimeString('zh-CN')
    storageWarning.value = ''
  } catch { storageWarning.value = '无法在此浏览器保存副本，请及时保存到服务器。' }
}
watch(form, () => {
  if (!ready.value || recovery.value || closed) return
  clearTimeout(timer)
  timer = setTimeout(saveLocal, 600)
}, { flush: 'sync' })
function recover() {
  if (!recovery.value) return
  Object.assign(form, recovery.value.form)
  if (isEditing.value) form.slug = originalSlug.value
  recovery.value = null
  saveLocal()
}
function discard() {
  if (!confirm('确定放弃本机未提交的修改？服务器上的文章不会改变。')) return
  recovery.value = null
  saveLocal()
}
function clearDraft() {
  clearTimeout(timer)
  closed = true
  try { if (key && localStorage.getItem(key) === stored) localStorage.removeItem(key) } catch { /* Storage disabled */ }
  draftSavedAt.value = ''
}
onMounted(async () => {
  const account = user.value
  if (!account) { errorMsg.value = '请重新登录'; return }
  key = `nebula-draft:v2:${account.id}:${account.username}:${isEditing.value?'article:'+editingSlug.value:'new'}`
  loadImages()
  categoriesApi.list().then(rows => { categories.value = rows }).catch(() => { errorMsg.value = '分类加载失败' })
  if (isEditing.value) {
    loadingArticle.value = true
    try {
      const detail = await request<import('~/types/article').ArticleDetail>(`/api/me/articles/${encodeURIComponent(editingSlug.value)}`)
      if (closed) return
      originalSlug.value = detail.slug
      serverVersion.value = detail.updatedAt
      serverDraft.value = detail.status === 'DRAFT'
      Object.assign(form, { cover:detail.cover||'',pinned:!!detail.pinned,schedule:localTime(detail.scheduledAt),title: detail.title, slug: detail.slug, summary: detail.summary ?? '',
        tags: detail.tags.join(','), content: detail.content, categoryId: detail.categoryId, status: detail.status })
    } catch (e) { errorMsg.value = e instanceof Error ? e.message : '加载文章失败'; return }
    finally { loadingArticle.value = false }
  }
  baseline = JSON.stringify(form)
  try {
    stored = localStorage.getItem(key)
    if (stored) {
      const copy: Draft = JSON.parse(stored)
      if (typeof copy.form?.content !== 'string' || typeof copy.form.title !== 'string') throw Error()
      recovery.value = copy
    }
  } catch { storageWarning.value = '无法读取本地副本，请检查浏览器存储。' }
  ready.value = true
  window.addEventListener('pagehide', saveLocal)
})
onBeforeUnmount(() => {
  saveLocal()
  closed = true
  window.removeEventListener('pagehide', saveLocal)
})

const previewHtml = computed(() =>
  form.content ? renderMarkdown(form.content) : '<span class="muted">开始输入后这里会显示预览</span>'
)

/** 从标题生成 slug：中文标题会生成不了，就用时间戳兜底 */
function generateSlug() {
  const fromTitle = form.title
    .toLowerCase()
    .replace(/[^\w\s-]/g, '')
    .trim()
    .replace(/[\s_-]+/g, '-')

  form.slug = fromTitle || `post-${Date.now()}`
}

async function onSubmit(draftOnly = false) {
  if (!ready.value || recovery.value || submitting.value) return
  errorMsg.value = ''
  successMsg.value = ''

  if (loadingArticle.value) {
    errorMsg.value = '文章还在加载，请稍候'
    return
  }

  // 前端校验，给用户即时反馈（后端还会再校验一次）
  if (!form.title.trim()) {
    errorMsg.value = '请填写标题'
    return
  }
  if (!form.content.trim()) {
    errorMsg.value = '请填写正文'
    return
  }

  submitting.value = true
  try {
    const payload = buildPayload()
    if (form.schedule && new Date(form.schedule).getTime() <= Date.now()) throw new Error('请设置将来的发布时间')
    if (draftOnly) payload.status = 'DRAFT'

    const saved = isEditing.value
      ? await articlesApi.update(originalSlug.value, payload)
      : await articlesApi.create(payload)
    clearDraft()
    if (draftOnly) {
      if (!isEditing.value) {
        await router.replace({path: route.path, query: {slug: saved.slug}})
      } else {
        form.status = 'DRAFT'
        baseline = JSON.stringify(form)
        serverVersion.value = saved.updatedAt
        stored = null
        closed = false
        await loadHistory()
        successMsg.value = '服务器草稿已更新'
      }
      return
    }
    await router.push(saved.status === 'DRAFT' ? backTo : `/article/${saved.slug}`)
  } catch (e) {
    errorMsg.value = e instanceof Error ? e.message : '提交失败'
  } finally {
    submitting.value = false
  }
}

function saveDraft() { return onSubmit(true) }

function buildPayload() {
  return {
    slug: form.slug.trim() || generateSlugFallback(),
    title: form.title.trim(),
    summary: form.summary.trim() || undefined,
    content: form.content,
    categoryId: form.categoryId,
    tags: form.tags.trim() || undefined,
    pinned: form.pinned,
    cover: form.cover || null,
    scheduledAt: form.schedule ? new Date(form.schedule).toISOString() : null,
    status: form.schedule ? 'DRAFT' as const : form.status
  }
}

function generateSlugFallback(): string {
  const t = form.title
    .toLowerCase()
    .replace(/[^\w\s-]/g, '')
    .trim()
    .replace(/[\s_-]+/g, '-')
  return t || `post-${Date.now()}`
}
</script>

<style scoped>
.format-tools,.publish-options{display:flex;align-items:center;gap:8px;flex-wrap:wrap;margin:8px 0}.publish-options{padding:14px;border-radius:10px;background:var(--color-surface);gap:20px}.publish-options img{border-radius:8px}.old-text{white-space:pre-wrap;max-height:220px;overflow:auto}summary{cursor:pointer;padding:8px 0}
.recovery { padding: 16px; border: 1px solid var(--color-border); border-radius: 12px; margin-bottom: 16px; background: var(--color-surface); }
.recovery details { margin: 10px 0; }
.recovery pre { white-space: pre-wrap; overflow-wrap: anywhere; max-height: 240px; overflow: auto; }
.recovery button { margin: 4px; }
</style>
