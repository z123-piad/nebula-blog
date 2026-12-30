<template>
  <div class="page">
    <h1>{{ isEditing ? '编辑文章' : '写文章' }}</h1>
    <p class="lead">
      {{ isEditing ? `正在修改：/${editingSlug}` : '支持 Markdown 语法' }}
    </p>

    <div v-if="loadingArticle" class="state">正在加载正文…</div>
    <div v-else-if="isEditing && !originalSlug" class="alert error">{{errorMsg || '文章暂不可用'}} <NuxtLink to="/me">返回个人中心</NuxtLink></div>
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
        <span class="label">标题 *</span>
        <input
          v-model="form.title"
          type="text"
          class="input"
          placeholder="给文章起个标题"
          required
          maxlength="200"
        />
      </label>

      <!-- slug -->
      <label class="field">
        <span class="label">URL 标识（slug）</span>
        <input
          v-model="form.slug"
          type="text"
          class="input"
          placeholder="留空则自动生成"
          maxlength="200"
          :disabled="isEditing"
        />
        <span class="hint">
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
        <span class="label">摘要</span>
        <textarea
          v-model="form.summary"
          class="input textarea"
          rows="2"
          placeholder="一句话介绍这篇文章，列表页会显示"
          maxlength="500"
        />
        <span class="hint">{{ form.summary.length }}/500</span>
      </label>

      <label class="field"><span class="label">分类</span><select class="input" v-model="form.categoryId"><option :value="null">未分类</option><option v-for="c in categories" :key="c.id" :value="c.id">{{c.name}}</option></select></label>
      <!-- 标签 -->
      <label class="field">
        <span class="label">标签</span>
        <input
          v-model="form.tags"
          type="text"
          class="input"
          placeholder="用逗号分隔，如：java,spring,后端"
          maxlength="300"
        />
      </label>

      <!-- 正文 -->
      <div class="field">
        <span class="label">正文 *（Markdown） · {{ form.content.length }} 字 · 约 {{Math.max(1,Math.ceil(form.content.length/400))}} 分钟</span>
        <div class="editor-split">
          <textarea
            v-model="form.content"
            class="input textarea code"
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
        <span class="label">状态</span>
        <select v-model="form.status" class="input select">
          <option value="DRAFT">草稿（不对前台展示）</option>
          <option value="PUBLISHED">发布</option>
        </select>
      </label>

      <!-- 错误提示 -->
      <div v-if="errorMsg" class="alert error">
        {{ errorMsg }}
      </div>

      <!-- 成功提示 -->
      <div v-if="successMsg" class="alert success">
        {{ successMsg }}
      </div>

      <div class="actions">
        <button type="submit" class="btn btn-primary" :disabled="submitting">
          {{
            submitting
              ? '提交中…'
              : isEditing
                ? '保存修改'
                : '提交'
          }}
        </button>
        <button
          v-if="!isEditing || serverDraft"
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
  slug: '',
  summary: '',
  tags: '',
  categoryId: null as number | null,
  content: '',
  status: 'DRAFT' as 'DRAFT' | 'PUBLISHED'
})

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
  categoriesApi.list().then(rows => { categories.value = rows }).catch(() => { errorMsg.value = '分类加载失败' })
  if (isEditing.value) {
    loadingArticle.value = true
    try {
      const detail = await request<import('~/types/article').ArticleDetail>(`/api/me/articles/${encodeURIComponent(editingSlug.value)}`)
      if (closed) return
      originalSlug.value = detail.slug
      serverVersion.value = detail.updatedAt
      serverDraft.value = detail.status === 'DRAFT'
      Object.assign(form, { title: detail.title, slug: detail.slug, summary: detail.summary ?? '',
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
    status: form.status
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
.recovery { padding: 16px; border: 1px solid var(--color-border); border-radius: 12px; margin-bottom: 16px; background: var(--color-surface); }
.recovery details { margin: 10px 0; }
.recovery pre { white-space: pre-wrap; overflow-wrap: anywhere; max-height: 240px; overflow: auto; }
.recovery button { margin: 4px; }
</style>
