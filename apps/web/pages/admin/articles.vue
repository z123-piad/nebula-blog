<template>
  <div>
    <div class="page-head">
      <div>
        <h1 class="admin-title">文章管理</h1>
        <p class="admin-sub">管理已发布文章和草稿</p>
      </div>
      <div class="page-head-actions">
        <button class="btn btn-ghost" :disabled="loading || deleting" @click="reload">
          🔄 刷新
        </button>
        <NuxtLink to="/admin/editor" class="btn btn-primary">✍️ 写文章</NuxtLink>
      </div>
    </div>

    <!-- 筛选条 -->
    <div class="table-filters">
      <input v-model="keyword" class="form-input" style="max-width:200px" placeholder="搜索标题、摘要、地址" @input="filterRows">
      <select v-model="statusFilter" :disabled="loading || deleting" class="form-select" @change="filterRows">
        <option :value="''">全部状态</option>
        <option value="PUBLISHED">已发布</option>
        <option value="DRAFT">草稿</option>
      </select>
      <select v-model="category" class="form-select" aria-label="分类" @change="filterRows"><option value="">全部分类</option><option value="none">未分类</option><option v-for="c in categories" :key="c.id" :value="String(c.id)">{{c.name}}</option></select>
      <select v-model="tag" class="form-select" aria-label="标签" @change="filterRows"><option value="">全部标签</option><option v-for="[name] in tags" :key="name">{{name}}</option></select>
      <button class="btn" @click="reset">重置</button>
      <span class="muted small">共 {{ total }} 篇</span>
      <NuxtLink v-if="isAdmin" to="/admin/trash" class="btn btn-sm">回收站</NuxtLink>
      <template v-if="isAdmin && selected.length">
        <button class="btn btn-sm btn-primary" :disabled="loading || deleting" @click="changeStatus('PUBLISHED')">立即发布</button>
        <button class="btn btn-sm" :disabled="loading || deleting" @click="changeStatus('DRAFT')">撤回为草稿</button>
      </template>
      <button v-if="isAdmin && selected.length" class="btn btn-sm btn-danger" :disabled="loading || deleting" @click="remove(selected)">移入回收站（{{ selected.length }}）</button>
    </div>

    <div v-if="error" class="notice error">{{ error }}</div>
    <div v-if="notice" class="notice success">{{ notice }}</div>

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
              <th v-if="isAdmin"><input type="checkbox" aria-label="全选本页" :disabled="loading || deleting" :checked="selected.length === articles.length" :indeterminate="selected.length > 0 && selected.length < articles.length" @change="selected = selected.length === articles.length ? [] : articles.map(a => a.id)"></th>
              <th>标题</th>
              <th>分类</th><th>状态</th>
              <th>标签</th>
              <th>阅读</th>
              <th>发布时间</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="a in articles" :key="a.id">
              <td v-if="isAdmin"><input v-model="selected" type="checkbox" :value="a.id" :aria-label="`选择${a.title}`" :disabled="loading || deleting"></td>
              <td>
                <div class="art-title">{{a.pinned?'📌 ':''}}{{ a.title }}</div>
                <div class="muted small mono">/{{ a.slug }}</div>
              </td>
              <td><span class="tag tag-purple">{{categories.find(c=>c.id===a.categoryId)?.name || '未分类'}}</span></td>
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
              <td class="muted small">{{ a.scheduledAt ? '定时 '+formatDate(a.scheduledAt) : a.publishedAt ? formatDate(a.publishedAt) : '—' }}</td>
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
                  <NuxtLink :to="`/admin/editor?slug=${encodeURIComponent(a.slug)}`" class="btn btn-sm">
                    编辑
                  </NuxtLink>
                  <button
                    class="btn btn-sm btn-danger"
                    :disabled="loading || deleting"
                    v-if="isAdmin" @click="remove([a.id])"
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


useHead({ title: '文章管理' })
definePageMeta({ middleware: 'admin', layout: 'admin' })

const {isAdmin}=useAuth()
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
const query=useRoute().query
const statusFilter=ref(query.status==='DRAFT'?'DRAFT':'')
const keyword=ref(''),category=ref(''),tag=ref(typeof query.tag==='string'?query.tag:'')
const categories=ref<import('~/types/category').Category[]>([])
const inventory=ref<ArticleSummary[]>([])
const tags=computed(()=>tagCounts(inventory.value))
function reset(){keyword.value=category.value=tag.value=statusFilter.value='';filterRows()}
function filterRows(){page.value=0;showPage()}
function showPage(){
  const q=keyword.value.trim().toLowerCase()
  const rows=inventory.value.filter(a=>(!q || [a.title,a.slug,a.summary].join(' ').toLowerCase().includes(q)) && (!statusFilter.value || a.status===statusFilter.value) && (!tag.value || a.tags.includes(tag.value)) && (!category.value || String(a.categoryId??'none')===category.value))
  total.value=rows.length; totalPages.value=Math.ceil(rows.length/PAGE_SIZE)
  page.value=Math.min(page.value,Math.max(0,totalPages.value-1));selected.value=[]
  articles.value=rows.slice(page.value*PAGE_SIZE,(page.value+1)*PAGE_SIZE)
}

const PAGE_SIZE = 20

async function load() {
  loading.value = true
  error.value = ''
  try {
    const [rows,cats]=await Promise.all([loadAdminInventory(),categoriesApi.list()])
    inventory.value=rows;categories.value=cats;showPage()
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
  showPage()
  // 翻页后滚回顶部，否则用户停在旧位置看不到新数据
  if (import.meta.client) window.scrollTo({ top: 0, behavior: 'smooth' })
}

function flash(msg: string) {
  notice.value = msg
  setTimeout(() => {
    if (notice.value === msg) notice.value = ''
  }, 3000)
}

async function changeStatus(status:'PUBLISHED'|'DRAFT') {
  const ids=[...selected.value]
  const action=status==='PUBLISHED'?'立即公开':'撤回为草稿'
  const scheduled=articles.value.filter(a=>ids.includes(a.id)&&a.scheduledAt).length
  if(!ids.length || deleting.value || !confirm(`确定将所选 ${ids.length} 篇文章${action}？${scheduled?`其中 ${scheduled} 篇的定时计划将被取消。`:''}`))return
  deleting.value=true;error.value='';notice.value=''
  try{
    const count=await request<number>('/api/admin/articles/batch/status',{method:'PUT',body:JSON.stringify({ids,status})})
    await load();flash(`已更新 ${count} 篇，${ids.length-count} 篇状态未变`)
  }catch(e){error.value=e instanceof Error?e.message:'更新失败，请刷新后重试'}finally{deleting.value=false}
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
