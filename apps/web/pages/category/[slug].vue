<template>
  <div class="category-page">
    <div v-if="pending" class="empty">加载中…</div>
    <div v-else-if="error" class="empty">
      {{ error }}
      <p><NuxtLink to="/categories">← 返回分类列表</NuxtLink></p>
    </div>

    <template v-else-if="category">
      <header class="category-head">
        <div class="category-icon">📁</div>
        <div>
          <h1>{{ category.name }}</h1>
          <p class="muted">
            {{ category.description || '暂无描述' }} ·
            {{ category.articleCount ?? 0 }} 篇文章
          </p>
        </div>
        <NuxtLink to="/categories" class="btn btn-sm btn-outline">全部分类</NuxtLink>
      </header>

      <div v-if="articles.length === 0" class="empty">
        <div class="empty-ico">📂</div>
        <div class="empty-title">这个分类下还没有文章</div>
        <div class="empty-desc">换个分类看看，或去 <NuxtLink to="/archive">归档</NuxtLink> 浏览全部文章</div>
      </div>

      <ul v-else class="article-list">
        <li v-for="a in articles" :key="a.id" class="article-item">
          <NuxtLink :to="`/article/${a.slug}`" class="article-link">
            <h2>{{ a.title }}</h2>
            <p class="muted">{{ a.summary }}</p>
            <div class="article-meta muted">
              <time>{{ formatDate(a.publishedAt) }}</time>
              <span>👁 {{ a.viewCount ?? 0 }}</span>
              <span v-if="a.tags" class="tags">{{ a.tags }}</span>
            </div>
          </NuxtLink>
        </li>
      </ul>
    </template>
  </div>
</template>

<script setup lang="ts">
import { articlesApi, categoriesApi } from '~/composables/useApi'
import type { Category } from '~/types/category'
import type { ArticleSummary, Page } from '~/types/article'

const route = useRoute()
const slug = computed(() => String(route.params.slug))

const category = ref<Category | null>(null)
const articles = ref<ArticleSummary[]>([])
const pending = ref(true)
const error = ref('')

useHead({
  title: computed(() =>
    category.value ? `${category.value.name} - Nebula Blog` : '分类 - Nebula Blog'
  )
})

async function load() {
  pending.value = true
  error.value = ''
  try {
    category.value = await categoriesApi.detail(slug.value)

    // 按分类 id 过滤文章列表
    const qs = new URLSearchParams()
    qs.set('page', '0')
    qs.set('size', '100')
    if (category.value.id) qs.set('categoryId', String(category.value.id))
    const page: Page<ArticleSummary> = await articlesApi.list(`?${qs.toString()}`)
    articles.value = page.content ?? []
  } catch (e) {
    error.value = e instanceof Error ? e.message : '分类不存在'
  } finally {
    pending.value = false
  }
}

function formatDate(iso: string | null | undefined): string {
  if (!iso) return ''
  return new Date(iso).toLocaleDateString('zh-CN')
}

watch(slug, load)
onMounted(load)
</script>

<style scoped>
.category-page {
  max-width: 860px;
  margin: 0 auto;
}

.category-head {
  display: flex;
  align-items: center;
  gap: 16px;
  margin-bottom: 24px;
}

.category-icon {
  width: 52px;
  height: 52px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 26px;
  background: linear-gradient(135deg, var(--color-accent), #8b5cf6);
  border-radius: 12px;
}

.category-head h1 {
  font-size: 24px;
  margin: 0 0 4px;
}

.category-head p {
  margin: 0;
  font-size: 13px;
}

.category-head .btn {
  margin-left: auto;
}

.article-list {
  list-style: none;
  margin: 0;
  padding: 0;
}

.article-item {
  border-bottom: 1px solid var(--color-border);
}

.article-link {
  display: block;
  padding: 16px 4px;
  text-decoration: none;
  color: inherit;
}

.article-link:hover h2 {
  color: var(--color-accent);
}

.article-link h2 {
  font-size: 17px;
  margin: 0 0 6px;
  transition: color 0.15s;
}

.article-link p {
  font-size: 13px;
  margin: 0 0 8px;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.article-meta {
  display: flex;
  gap: 14px;
  font-size: 12px;
}

.tags {
  color: var(--color-accent);
}
</style>
