<template>
  <div class="page">
    <h1>写文章</h1>
    <p class="lead">支持 Markdown 语法</p>

    <form class="editor" @submit.prevent="onSubmit">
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
        />
        <span class="hint">
          用于地址栏，只能包含小写字母、数字和连字符。
          <button type="button" class="link" @click="generateSlug">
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
        <span class="label">正文 *（Markdown）</span>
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
          {{ submitting ? '提交中…' : '提交' }}
        </button>
        <button type="button" class="btn" :disabled="submitting" @click="saveDraft">
          仅存草稿
        </button>
        <NuxtLink to="/" class="btn btn-ghost">取消</NuxtLink>
        <span v-if="draftSavedAt" class="muted small draft-hint">
          草稿已本地保存 {{ draftSavedAt }}
        </span>
      </div>
    </form>
  </div>
</template>

<script setup lang="ts">
import { renderMarkdown } from '~/composables/useMarkdown'
import { articlesApi } from '~/composables/useApi'

useHead({ title: '写文章' })

// 写文章需要登录。路由中间件在页面渲染前拦截，
// 比在模板里 v-if 隐藏按钮更可靠 —— 直接改 URL 也进不来。
definePageMeta({ middleware: 'auth' })

const router = useRouter()
const config = useRuntimeConfig()

const form = reactive({
  title: '',
  slug: '',
  summary: '',
  tags: '',
  content: '',
  status: 'DRAFT' as 'DRAFT' | 'PUBLISHED'
})

const submitting = ref(false)
const errorMsg = ref('')
const successMsg = ref('')
const draftSavedAt = ref('')

// 本地草稿自动保存：每 3 秒存一次，避免刷新丢失
const DRAFT_KEY = 'nebula-draft'
let draftTimer: ReturnType<typeof setInterval> | null = null

function saveDraftLocal() {
  if (!import.meta.client) return
  const hasContent = form.title || form.content
  if (!hasContent) return
  localStorage.setItem(DRAFT_KEY, JSON.stringify(form))
  draftSavedAt.value = new Date().toLocaleTimeString('zh-CN')
}

function restoreDraft() {
  if (!import.meta.client) return
  const raw = localStorage.getItem(DRAFT_KEY)
  if (!raw) return
  try {
    const saved = JSON.parse(raw)
    // 只在当前表单为空时恢复，避免覆盖正在写的内容
    if (!form.title && !form.content && (saved.title || saved.content)) {
      Object.assign(form, saved)
      draftSavedAt.value = '（已恢复）'
    }
  } catch {
    // 损坏的草稿直接丢弃
    localStorage.removeItem(DRAFT_KEY)
  }
}

onMounted(() => {
  restoreDraft()
  draftTimer = setInterval(saveDraftLocal, 3000)
})

onBeforeUnmount(() => {
  if (draftTimer) clearInterval(draftTimer)
})

function clearDraft() {
  if (!import.meta.client) return
  localStorage.removeItem(DRAFT_KEY)
  draftSavedAt.value = ''
}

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

async function onSubmit() {
  errorMsg.value = ''
  successMsg.value = ''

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
    const created = await articlesApi.create(payload)

    clearDraft()

    // 发布成功后跳到详情页，草稿则回列表
    if (form.status === 'PUBLISHED') {
      await router.push(`/article/${created.slug}`)
    } else {
      await router.push('/')
    }
  } catch (e) {
    errorMsg.value = e instanceof Error ? e.message : '提交失败'
  } finally {
    submitting.value = false
  }
}

/** 仅存草稿：不跳转，留在当前页给用户继续写 */
async function saveDraft() {
  errorMsg.value = ''
  successMsg.value = ''

  if (!form.title.trim() && !form.content.trim()) {
    errorMsg.value = '标题和正文至少填一个'
    return
  }

  submitting.value = true
  try {
    // 草稿状态强制写成 DRAFT，忽略下拉框的选择
    const payload = { ...buildPayload(), status: 'DRAFT' as const }
    const created = await articlesApi.create(payload)
    clearDraft()
    successMsg.value = `草稿已保存（slug: ${created.slug}）`
  } catch (e) {
    errorMsg.value = e instanceof Error ? e.message : '保存失败'
  } finally {
    submitting.value = false
  }
}

function buildPayload() {
  return {
    slug: form.slug.trim() || generateSlugFallback(),
    title: form.title.trim(),
    summary: form.summary.trim() || undefined,
    content: form.content,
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
