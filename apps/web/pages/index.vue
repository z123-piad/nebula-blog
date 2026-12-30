<template>
  <div class="page">
    <!-- 顶部：标题 + 搜索框 -->
    <section class="hero">
      <h1>最新文章</h1>
      <p class="lead">用最新技术栈从零搭建的个人博客</p>

      <form class="search" @submit.prevent="onSearch">
        <input
          v-model="keywordInput"
          type="search"
          placeholder="搜索文章标题或摘要…"
          class="search-input"
        />
        <button type="submit" class="btn">搜索</button>
        <button
          v-if="keyword"
          type="button"
          class="btn btn-ghost"
          @click="clearSearch"
        >
          清除
        </button>
      </form>
    </section>

    <!-- 标签筛选 -->
    <section v-if="tags.length" class="tags">
      <button
        class="tag"
        :class="{ active: !activeTag }"
        @click="selectTag('')"
      >
        全部
      </button>
      <button
        v-for="t in tags"
        :key="t"
        class="tag"
        :class="{ active: activeTag === t }"
        @click="selectTag(t)"
      >
        {{ t }}
      </button>
    </section>

    <!-- 加载中 -->
    <div v-if="pending" class="state">加载中…</div>

    <!-- 出错 -->
    <div v-else-if="error" class="state error">
      加载失败：{{ error.message }}
      <p class="muted small">请确认后端已启动</p>
    </div>

    <!-- 空状态 -->
    <div v-else-if="!articles.length" class="state empty">
      <p>没有找到文章</p>
      <p class="muted small">
        {{ keyword || activeTag ? '换个关键词或标签试试' : '还没有发布过文章' }}
      </p>
    </div>

    <!-- 文章列表 -->
    <div v-else class="list">
      <article
        v-for="a in articles"
        :key="a.slug"
        class="card article-card"
      >
        <div class="article-meta">
          <time>{{ formatDate(a.publishedAt) }}</time>
          <span class="dot">·</span>
          <!--
            列表接口不返回 content（只有 detail 接口才有），
            所以这里不能用 extractExcerpt(a.content)。
            阅读时长按 summary 估算即可 —— 详情页会用真正文重新算一遍。
          -->
          <span>{{ readMinutes(a.summary || a.title) }} 分钟阅读</span>
          <span class="dot">·</span>
          <span>{{ a.viewCount }} 次阅读</span>
        </div>

        <h2 class="article-title">
          <NuxtLink :to="`/article/${a.slug}`">{{ a.title }}</NuxtLink>
        </h2>

        <p class="article-summary">
          <!-- summary 为空时（后端没写摘要）降级用标题，不能去读 content -->
          {{ a.summary || a.title }}
        </p>

        <div class="article-footer">
          <div class="article-tags">
            <span v-for="t in a.tags" :key="t" class="badge">#{{ t }}</span>
          </div>
          <NuxtLink :to="`/article/${a.slug}`" class="read-more">
            阅读全文 →
          </NuxtLink>
        </div>
      </article>
    </div>

    <!-- 分页 -->
    <nav v-if="totalPages > 1" class="pagination">
      <button
        class="btn"
        :disabled="page === 0"
        @click="gotoPage(page - 1)"
      >
        ← 上一页
      </button>
      <span class="page-info">第 {{ page + 1 }} / {{ totalPages }} 页</span>
      <button
        class="btn"
        :disabled="page >= totalPages - 1"
        @click="gotoPage(page + 1)"
      >
        下一页 →
      </button>
    </nav>
  </div>
</template>

<script setup lang="ts">
import type {
  ArticleDetail,
  ArticleSummary,
  Page
} from '~/types/article'
import { extractExcerpt, estimateReadMinutes } from '~/composables/useMarkdown'
import { authFetchOptions } from '~/composables/useApi'

const config = useRuntimeConfig()
// 同源部署时 apiBase 为空串，useFetch 走相对路径（经 dev proxy 转发到后端）；
// 需要跨域直连时用 NUXT_PUBLIC_API_BASE 环境变量覆盖。
const apiBase = (config.public.apiBase as string) || ''
const fetchBase = apiBase || undefined

// ---- 状态 ----
const page = ref(0)
const keyword = ref('')
const activeTag = ref('')
const keywordInput = ref('')

const PAGE_SIZE = 5

// ---- 数据获取 ----
// useFetch 的 key 必须包含所有影响结果的参数，否则切换筛选时不会重新请求
// 显式给泛型：不给的话 useFetch 推出来是 {}，模板里取字段全是 TS 报错。
// 泛型必须和后端 ArticleController 的返回结构一致 —— 这是前后端契约。
const { data, pending, error } = await useFetch<Page<ArticleSummary>>('/api/articles', {
  key: () => `articles-${page.value}-${keyword.value}-${activeTag.value}`,
  ...(fetchBase ? { baseURL: fetchBase } : {}),
  ...authFetchOptions(),
  query: computed(() => ({
    page: page.value,
    size: PAGE_SIZE,
    ...(keyword.value ? { keyword: keyword.value } : {}),
    ...(activeTag.value ? { tag: activeTag.value } : {})
  })),
  // 列表页不做 SSR 强依赖，失败时前端兜底显示
  lazy: false
})

const { data: tagData } = await useFetch<string[]>('/api/tags', {
  key: 'tags',
  ...(fetchBase ? { baseURL: fetchBase } : {}),
  ...authFetchOptions(),
  lazy: true
})

const articles = computed(() => data.value?.content ?? [])
const totalPages = computed(() => data.value?.totalPages ?? 0)
const tags = computed(() => tagData.value ?? [])

// SEO
useHead({
  title: 'Nebula Blog',
  meta: [
    {
      name: 'description',
      content: '用最新技术栈从零搭建的个人博客 —— Spring Boot 3.5.3 + Java 25 + Nuxt 4'
    }
  ]
})

// ---- 交互 ----
function gotoPage(p: number) {
  page.value = Math.max(0, p)
  // 滚回顶部，避免翻页后停在页面中间
  if (import.meta.client) window.scrollTo({ top: 0, behavior: 'smooth' })
}

function onSearch() {
  keyword.value = keywordInput.value.trim()
  page.value = 0
}

function clearSearch() {
  keyword.value = ''
  keywordInput.value = ''
  page.value = 0
}

function selectTag(tag: string) {
  activeTag.value = tag
  page.value = 0
}

/** 阅读时长估算（分钟） */
function readMinutes(content: string): number {
  return estimateReadMinutes(content)
}

/** 把 ISO 时间格式化成 "2026-12-29" */
function formatDate(iso: string | null): string {
  if (!iso) return ''
  const d = new Date(iso)
  if (Number.isNaN(d.getTime())) return ''
  return d.toLocaleDateString('zh-CN', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit'
  })
}
</script>
