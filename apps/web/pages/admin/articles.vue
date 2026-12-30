<template>
  <div>
    <div class="page-head">
      <div>
        <h1 class="admin-title">文章管理</h1>
        <p class="admin-sub">查看全部文章（含草稿），按状态筛选</p>
      </div>
      <div class="page-head-actions">
        <button class="btn btn-ghost" :disabled="loading || deleting" @click="reload">
          🔄 刷新
        </button>
        <NuxtLink to="/write" class="btn btn-primary">✍️ 写文章</NuxtLink>
      </div>
    </div>

    <!-- 筛选条 -->
    <div class="table-filters">
      <select v-model="statusFilter" :disabled="loading || deleting" class="form-select" @change="reload">
        <option :value="''">全部状态</option>
        <option value="PUBLISHED">已发布</option>
        <option value="DRAFT">草稿</option>
      </select>
      <span class="muted small">共 {{ total }} 篇</span>
      <NuxtLink to="/admin/trash" class="btn btn-sm">回收站</NuxtLink>
      <button v-if="selected.length" class="btn btn-sm btn-danger" :disabled="loading || deleting" @click="remove(selected)">移入回收站（{{ selected.length }}）</button>
    </div>

    <div v-if="error" class="alert error">{{ error }}</div>
    <div v-if="notice" class="alert success">{{ notice }}</div>

    <div v-if="loading && !articles.length" class="state">加载中…</div>
    <div v-else-if="!articles.length" class="empty">
      <div class="empty-ico">📝</div>
      <div class="empty-title">{{ statusFilter ? '这个状态下还没有文章' : '还没有文章' }}</div>
      <div class="empty-desc">点右上角「写文章」开始创作</div>
    </div>

    <template v-else>
      <div class="table-wrap">
        <table class="data-table">
          <thead>
            <tr>
              <th><input type="checkbox" aria-label="全选本页" :disabled="loading || deleting" :checked="selected.length === articles.length" :indeterminate="selected.length > 0 && selected.length < articles.length" @change="selected = selected.length === articles.length ? [] : articles.map(a => a.id)"></th>
              <th>标题</th>
              <th>状态</th>
              <th>标签</th>
              <th>阅读</th>
              <th>更新时间</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="a in articles" :key="a.id">
              <td><input v-model="selected" type="checkbox" :value="a.id" :aria-label="`选择${a.title}`" :disabled="loading || deleting"></td>
              <td>
                <div class="art-title">{{ a.title }}</div>
                <div class="muted small mono">/{{ a.slug }}</div>
              </td>
              <td>
                <span :class="a.status === 'PUBLISHED' ? 'badge badge-ok' : 'badge badge-warn'">
                  {{ a.status === 'PUBLISHED' ? '已发布' : '草稿' }}
                </span>
              </td>
              <td>
                <div class="tag-cell">
                  <span v-for="t in a.tags" :key="t" class="tag">{{ t }}</span>
                  <span v-if="!a.tags.length" class="muted">—</span>
                </div>
              </td>
              <td class="muted">{{ a.viewCount }}</td>
              <td class="muted small">{{ formatDate(a.updatedAt) }}</td>
              <td>
                <div class="row-actions">
                  <!-- 草稿只有作者本人（或管理员）能预览：后端会挡 -->
                  <NuxtLink
                    v-if="a.status === 'PUBLISHED'"
                    :to="`/article/${a.slug}`"
                    class="btn btn-sm"
                  >
                    查看
                  </NuxtLink>
                  <NuxtLink :to="`/write?slug=${encodeURIComponent(a.slug)}`" class="btn btn-sm">
                    编辑
                  </NuxtLink>
                  <button
                    class="btn btn-sm btn-danger"
                    :disabled="loading || deleting"
                    @click="remove([a.id])"
                  >
                    移入回收站
                  </button>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
      </div>

      <!-- 分页：后端返回的 totalPages 就是真实总数，不用自己算 -->
      <div v-if="totalPages > 1" class="pager">
        <button class="btn btn-sm" :disabled="page === 0 || loading || deleting" @click="go(page - 1)">
          ← 上一页
        </button>
        <span class="muted small">第 {{ page + 1 }} / {{ totalPages }} 页</span>
        <button class="btn btn-sm" :disabled="page >= totalPages - 1 || loading || deleting" @click="go(page + 1)">
          下一页 →
        </button>
      </div>
    </template>
  </div>
</template>

<script setup lang="ts">
import type { ArticleSummary } from '~/types/article'
import type { ArticleFilter } from '~/types/admin'

useHead({ title: '文章管理' })
definePageMeta({ middleware: 'admin', layout: 'admin' })

const articles = ref<ArticleSummary[]>([])
const loading = ref(false)
const error = ref('')
const notice = ref('')
const page = ref(0)
const totalPages = ref(0)
const deleting = ref(false)
const selected = ref<number[]>([])
const total = ref(0)
/** '' = 全部。用字符串而不是 null 是因为 v-model 和 select 的配合更直接 */
const statusFilter = ref('')

const PAGE_SIZE = 20

async function load() {
  loading.value = true
  error.value = ''
  try {
    const res = await adminArticlesApi.list(page.value, PAGE_SIZE,
      (statusFilter.value || null) as ArticleFilter)
    selected.value = []
    total.value = res.totalElements
    articles.value = res.content
    totalPages.value = res.totalPages
  } catch (e) {
    error.value = e instanceof Error ? e.message : '加载失败'
  } finally {
    loading.value = false
  }
}

/** 筛选变化时回到第一页 —— 停在第 5 页切筛选通常会得到空页 */
function reload() {
  page.value = 0
  load()
}

function go(p: number) {
  page.value = p
  load()
  // 翻页后滚回顶部，否则用户停在旧位置看不到新数据
  if (import.meta.client) window.scrollTo({ top: 0, behavior: 'smooth' })
}

function flash(msg: string) {
  notice.value = msg
  setTimeout(() => {
    if (notice.value === msg) notice.value = ''
  }, 3000)
}

async function remove(ids: number[]) {
  const targets = articles.value.filter(a => ids.includes(a.id))
  const label = targets.length === 1 ? `「${targets[0]?.title}」` : `${targets.length} 篇文章`
  if (deleting.value || !targets.length || !confirm(`将${label}移入回收站？评论会保留，管理员可恢复文章。`)) return
  deleting.value = true
  const failed: string[] = []
  try {
    for (const article of targets) {
      try {
        await adminArticlesApi.remove(article.slug)
      } catch {
        failed.push(article.title)
      }
    }
    const moved = targets.length - failed.length
    if (moved === articles.value.length && page.value > 0) page.value--
    await load()
    if (moved) flash(`已将 ${moved} 篇文章移入回收站`)
    if (failed.length) error.value += ` 未移入回收站：${failed.join('、')}`
  } finally {
    deleting.value = false
  }
}

function formatDate(iso: string) {
  if (!iso) return '-'
  const d = new Date(iso)
  if (Number.isNaN(d.getTime())) return iso
  return d.toLocaleString('zh-CN', {
    year: 'numeric', month: '2-digit', day: '2-digit',
    hour: '2-digit', minute: '2-digit'
  })
}

onMounted(load)
</script>

<style scoped>
.page-head-actions {
  display: flex;
  gap: 8px;
  align-items: center;
  flex-wrap: wrap;
}

.art-title {
  font-weight: 500;
}

.mono {
  font-family: var(--font-mono);
}

.tag-cell {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
  max-width: 180px;
}

.table-filters {
  display: flex;
  gap: 10px;
  align-items: center;
  margin-bottom: 14px;
}

.pager {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 14px;
  margin-top: 18px;
}
</style>
