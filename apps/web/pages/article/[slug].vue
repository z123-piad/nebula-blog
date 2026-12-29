<template>
  <div class="page">
    <!-- 加载中 -->
    <div v-if="pending" class="state">加载中…</div>

    <!-- 出错 / 404 -->
    <div v-else-if="error || !article" class="state error">
      <h1>文章不存在</h1>
      <p class="muted">{{ error?.message || '这个地址下没有找到文章' }}</p>
      <p>
        <NuxtLink to="/" class="btn">← 返回首页</NuxtLink>
      </p>
    </div>

    <!-- 正常渲染 -->
    <article v-else class="article-detail">
      <header class="detail-header">
        <div class="article-meta">
          <time>{{ formatDate(article.publishedAt) }}</time>
          <span class="dot">·</span>
          <span>{{ article.viewCount }} 次阅读</span>
        </div>

        <h1>{{ article.title }}</h1>

        <p v-if="article.summary" class="detail-summary">
          {{ article.summary }}
        </p>

        <div v-if="article.tags.length" class="article-tags">
          <span v-for="t in article.tags" :key="t" class="badge">#{{ t }}</span>
        </div>
      </header>

      <!-- Markdown 正文 -->
      <!-- eslint-disable-next-line vue/no-v-html -->
      <div class="prose" v-html="html" />

      <footer class="detail-footer">
        <NuxtLink to="/" class="btn btn-ghost">← 返回首页</NuxtLink>
      </footer>
    </article>
  </div>
</template>

<script setup lang="ts">
import { renderMarkdown } from '~/composables/useMarkdown'

const route = useRoute()
const slug = computed(() => route.params.slug as string)

const config = useRuntimeConfig()
const apiBase = config.public.apiBase as string

const { data, pending, error } = await useFetch(`/api/articles/${slug.value}`, {
  key: `article-${slug.value}`,
  baseURL: apiBase
})

const article = computed(() => data.value ?? null)

// 标题用文章自己的标题
useHead({
  title: () => article.value?.title ?? '文章不存在'
})

const html = computed(() => renderMarkdown(article.value?.content ?? ''))

function formatDate(iso: string | null): string {
  if (!iso) return ''
  const d = new Date(iso)
  if (Number.isNaN(d.getTime())) return ''
  return d.toLocaleDateString('zh-CN', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit'
  })
}
</script>
