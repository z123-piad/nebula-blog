<template>
  <div class="archive-page">
    <header class="page-head">
      <h1>🗓️ 归档</h1>
      <p class="muted">
        共 {{ total }} 篇文章<template v-if="years.length > 0">
          · {{ years.length }} 个年份</template>
      </p>

      <div class="archive-filters">
        <input
          v-model="keyword"
          class="form-input"
          type="search"
          placeholder="搜索标题…"
          @input="onFilter"
        />
        <select v-model="categorySlug" class="form-select" @change="onFilter">
          <option value="">全部分类</option>
          <option v-for="c in categories" :key="c.id" :value="c.slug">
            {{ c.name }}（{{ c.articleCount ?? 0 }}）
          </option>
        </select>
      </div>
    </header>

    <div v-if="pending" class="empty">加载中…</div>
    <div v-else-if="error" class="empty">加载失败：{{ error }}</div>

    <div v-for="y in years" :key="y.year" class="archive-year">
      <h2 class="archive-year-title">
        {{ y.year }}<span class="muted">（{{ y.items.length }} 篇）</span>
      </h2>
      <ul class="archive-list">
        <li v-for="a in y.items" :key="a.id" class="archive-item">
          <time class="archive-date">{{ formatDate(a.publishedAt) }}</time>
          <NuxtLink :to="`/article/${a.slug}`" class="archive-title">
            {{ a.title }}
          </NuxtLink>
          <span v-if="a.categoryId" class="tag tag-blue">
            {{ categoryName(a.categoryId) }}
          </span>
        </li>
      </ul>
    </div>

    <div v-if="!pending && years.length === 0 && !error" class="empty">
      <div class="empty-ico">🗓️</div>
      <div class="empty-title">还没有文章</div>
      <div class="empty-desc">发布第一篇文章后，这里会按年份自动归档</div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { categoriesApi } from '~/composables/useApi'
import type { Category } from '~/types/category'
import type { ArticleSummary } from '~/types/article'

useHead({ title: '归档 - Nebula Blog' })

const keyword = ref('')
const categorySlug = ref('')
const categories = ref<Category[]>([])
const articles = ref<ArticleSummary[]>([])
const pending = ref(true)
const error = ref('')

/** 取全部已发布文章（归档要一次拿完，不分页） */
async function load() {
  pending.value = true
  error.value = ''
  try {
    const qs = new URLSearchParams()
    qs.set('page', '0')
    qs.set('size', '500')
    if (keyword.value) qs.set('keyword', keyword.value)
    if (categorySlug.value) {
      // 按分类过滤：先拿分类 id，再走列表接口的 categoryId 参数
      const cat = categories.value.find(c => c.slug === categorySlug.value)
      if (cat) qs.set('categoryId', String(cat.id))
    }
    const page = await articlesApi.list(`?${qs.toString()}`)
    articles.value = page.content ?? []
  } catch (e) {
    error.value = e instanceof Error ? e.message : String(e)
  } finally {
    pending.value = false
  }
}

function onFilter() {
  load()
}

/** 按年份分组，年份倒序，年内按发布时间倒序 */
const years = computed(() => {
  const map = new Map<number, ArticleSummary[]>()
  for (const a of articles.value) {
    if (!a.publishedAt) continue
    const y = new Date(a.publishedAt).getFullYear()
    if (!map.has(y)) map.set(y, [])
    map.get(y)!.push(a)
  }
  return [...map.entries()]
    .sort((x, y) => y[0] - x[0])
    .map(([year, items]) => ({
      year,
      items: items.sort(
        (x, y) =>
          new Date(y.publishedAt!).getTime() - new Date(x.publishedAt!).getTime()
      )
    }))
})

const total = computed(() => articles.value.length)

function formatDate(iso: string | null | undefined): string {
  if (!iso) return ''
  const d = new Date(iso)
  const mm = String(d.getMonth() + 1).padStart(2, '0')
  const dd = String(d.getDate()).padStart(2, '0')
  return `${mm}-${dd}`
}

function categoryName(id: number): string {
  return categories.value.find(c => c.id === id)?.name ?? ''
}

onMounted(async () => {
  try {
    categories.value = await categoriesApi.list()
  } catch {
    // 分类加载失败不影响归档主体
  }
  await load()
})
</script>

<style scoped>
.archive-page {
  max-width: 860px;
  margin: 0 auto;
}

.page-head h1 {
  font-size: 28px;
  margin: 0 0 6px;
}

.archive-filters {
  display: flex;
  gap: 10px;
  margin-top: 16px;
}

.archive-filters .form-input {
  flex: 1;
}

.archive-year {
  margin-top: 28px;
}

.archive-year-title {
  font-size: 18px;
  margin: 0 0 8px;
  padding-bottom: 6px;
  border-bottom: 1px solid var(--color-border);
}

.archive-list {
  list-style: none;
  margin: 0;
  padding: 0;
}

.archive-item {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 8px 4px;
  border-bottom: 1px dashed var(--color-border);
}

.archive-item:hover {
  background: var(--color-surface-2);
}

.archive-date {
  font-family: var(--font-mono);
  font-size: 13px;
  color: var(--color-muted);
  width: 52px;
  flex-shrink: 0;
}

.archive-title {
  flex: 1;
  color: var(--color-text);
  text-decoration: none;
}

.archive-title:hover {
  color: var(--color-accent);
}
</style>
