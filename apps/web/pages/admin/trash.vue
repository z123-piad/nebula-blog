<template>
  <div>
    <div class="page-head">
      <div>
        <h1 class="admin-title">回收站</h1>
        <p class="admin-sub">软删除的文章会保留评论，可恢复或永久删除</p>
      </div>
      <button class="btn btn-ghost" :disabled="loading || !!busySlug" @click="load">🔄 刷新</button>
    </div>

    <div v-if="error" class="notice error">{{ error }}</div>
    <div v-if="notice" class="notice success">{{ notice }}</div>

    <div v-if="loading && !articles.length" class="state">加载中…</div>
    <div v-else-if="!articles.length" class="empty">
      <div class="empty-ico">🗑️</div>
      <div class="empty-title">回收站是空的</div>
      <div class="empty-desc">删除的文章会暂时保存在这里</div>
    </div>
    <template v-else>
      <div class="table-wrap">
        <table class="data-table">
          <thead>
            <tr><th>文章</th><th>状态</th><th>作者</th><th>删除时间</th><th>操作</th></tr>
          </thead>
          <tbody>
            <tr v-for="article in articles" :key="article.id">
              <td>
                <div class="art-title">{{ article.title }}</div>
                <div class="muted small mono">/{{ article.slug }}</div>
              </td>
              <td><span class="badge badge-warn">{{ article.status === 'PUBLISHED' ? '恢复后公开' : '草稿' }}</span></td>
              <td class="muted">{{ article.authorId ? `用户 #${article.authorId}` : '历史文章' }}</td>
              <td class="muted small">{{ formatDate(article.deletedAt) }}</td>
              <td>
                <div class="row-actions">
                  <button class="btn btn-sm" :disabled="loading || !!busySlug" @click="restore(article)">恢复</button>
                  <button class="btn btn-sm btn-danger" :disabled="loading || !!busySlug" @click="purge(article)">永久删除</button>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <div v-if="totalPages > 1" class="pager">
        <button class="btn btn-sm" :disabled="page === 0 || loading || !!busySlug" @click="go(page - 1)">← 上一页</button>
        <span class="muted small">第 {{ page + 1 }} / {{ totalPages }} 页</span>
        <button class="btn btn-sm" :disabled="page >= totalPages - 1 || loading || !!busySlug" @click="go(page + 1)">下一页 →</button>
      </div>
    </template>
  </div>
</template>

<script setup lang="ts">
import type { ArticleSummary } from '~/types/article'

useHead({ title: '回收站' })
definePageMeta({ middleware: 'admin', layout: 'admin' })

const articles = ref<ArticleSummary[]>([])
const loading = ref(false)
const error = ref('')
const notice = ref('')
const busySlug = ref<string | null>(null)
const page = ref(0)
const totalPages = ref(0)

async function load() {
  loading.value = true
  error.value = ''
  try {
    const result = await adminTrashApi.list(page.value, 20)
    articles.value = result.content
    totalPages.value = result.totalPages
  } catch (e) {
    error.value = e instanceof Error ? e.message : '加载回收站失败'
  } finally {
    loading.value = false
  }
}

function go(nextPage: number) {
  page.value = nextPage
  load()
  if (import.meta.client) window.scrollTo({ top: 0, behavior: 'smooth' })
}

function flash(message: string) {
  notice.value = message
  setTimeout(() => { if (notice.value === message) notice.value = '' }, 3000)
}

async function restore(article: ArticleSummary) {
  if (article.status === 'PUBLISHED' && !confirm(`恢复后「${article.title}」将立即公开，继续吗？`)) return
  busySlug.value = article.slug
  error.value = ''
  try {
    await adminTrashApi.restore(article.slug)
    if (articles.value.length === 1 && page.value > 0) page.value--
    await load()
    flash(`已恢复「${article.title}」`)
  } catch (e) {
    error.value = e instanceof Error ? e.message : '恢复失败'
  } finally {
    busySlug.value = null
  }
}

async function purge(article: ArticleSummary) {
  if (!confirm(`确定永久删除「${article.title}」？\n\n文章和所有评论都会被彻底删除，无法恢复。`)) return
  busySlug.value = article.slug
  error.value = ''
  try {
    await adminTrashApi.purge(article.slug)
    if (articles.value.length === 1 && page.value > 0) page.value--
    await load()
    flash(`已永久删除「${article.title}」`)
  } catch (e) {
    error.value = e instanceof Error ? e.message : '永久删除失败'
  } finally {
    busySlug.value = null
  }
}

function formatDate(iso?: string | null) {
  if (!iso) return '-'
  const date = new Date(iso)
  return Number.isNaN(date.getTime()) ? iso : date.toLocaleString('zh-CN', {
    year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit'
  })
}

onMounted(load)
</script>

<style scoped>
.page-head { align-items: flex-start; }
.page-head > .btn { margin-top: 4px; }
.art-title { font-weight: 500; }
.mono { font-family: var(--font-mono); }
.pager { display: flex; align-items: center; justify-content: center; gap: 14px; margin-top: 18px; }
</style>
