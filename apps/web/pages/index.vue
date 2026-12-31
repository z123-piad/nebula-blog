<template>
  <div>
    <!-- ===== Hero：站点门面 ===== -->
    <section class="home-hero">
      <div class="home-hero-text">
        <span class="hero-hi">🌌 {{site?.name || 'Nebula Blog'}} · {{site?.subtitle || '从零搭建'}}</span>
        <h1>
          用最新技术栈<br />
          写作与<span class="grad">记录</span>
        </h1>
        <p class="hero-desc">
          Spring Boot 3.5 + Java 25 + Nuxt 4 —— 后端、前端、桌面端、移动端全部自己写，
          博客只是练习最新技术架构的载体。
        </p>

        <form class="hero-search" @submit.prevent="onSearch">
          <input
            v-model="keywordInput"
            type="search"
            class="form-input"
            placeholder="搜索文章标题或摘要…"
          />
          <button type="submit" class="btn btn-primary">搜索</button>
          <button
            v-if="keyword"
            type="button"
            class="btn btn-ghost"
            @click="clearSearch"
          >
            清除
          </button>
        </form>

        <div class="hero-stats">
          <div class="hero-stat">
            <b>{{ stats.articles }}</b>
            <span>篇文章</span>
          </div>
          <div class="hero-stat">
            <b>{{ stats.views }}</b>
            <span>次阅读</span>
          </div>
          <div class="hero-stat">
            <b>{{ stats.tags }}</b>
            <span>个标签</span>
          </div>
        </div>
      </div>

      <div class="hero-figure">
        <div class="hero-avatar-ring">
          <span class="avatar">星</span>
        </div>
        <p class="fig-caption">Nebula<br />个人技术博客</p>
      </div>
    </section>

    <!-- ===== 标签筛选 ===== -->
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

    <!-- ===== 主体：文章流 + 侧栏 ===== -->
    <div class="home-grid">
      <div class="home-main">
        <!-- 加载中 -->
        <div v-if="pending" class="state">加载中…</div>

        <!-- 出错 -->
        <div v-else-if="error" class="notice error">
          加载失败：{{ error.message }}
          <p class="muted small">请确认后端已启动</p>
        </div>

        <!-- 空状态 -->
        <div v-else-if="!articles.length" class="empty">
          <div class="empty-ico">📝</div>
          <div class="empty-title">没有找到文章</div>
          <div class="empty-desc">
            {{ keyword || activeTag ? '换个关键词或标签试试' : '还没有发布过文章' }}
          </div>
        </div>

        <!-- 文章列表 -->
        <template v-else>
          <div class="section-head">
            <h2>{{ keyword || activeTag ? '搜索结果' : '最新文章' }}</h2>
            <span class="muted small">共 {{ total }} 篇</span>
          </div>

          <div class="post-list">
            <article v-for="a in articles" :key="a.slug" class="post-item">
              <div class="post-item-body">
                <img v-if="a.cover" :src="a.cover" loading="lazy" alt="" style="width:100%;max-height:245px;object-fit:cover;border-radius:12px;margin-bottom:12px">
                <div v-if="a.tags.length" class="post-item-tags">
                  <span
                    v-for="(t, i) in a.tags"
                    :key="t"
                    class="tag"
                    :class="tagTone(i)"
                  >
                    {{ t }}
                  </span>
                </div>

                <h3>
                  <span v-if="a.pinned" class="tag tag-orange">置顶</span> <NuxtLink :to="`/article/${a.slug}`">{{ a.title }}</NuxtLink>
                </h3>

                <!--
                  列表接口不返回 content（只有 detail 接口才有），
                  所以这里不能用 extractExcerpt(a.content)。
                  阅读时长按 summary 估算即可 —— 详情页会用真正文重新算一遍。
                -->
                <p>{{ a.summary || a.title }}</p>

                <div class="post-item-meta">
                  <span>📅 {{ formatDate(a.publishedAt) }}</span>
                  <span>⏱ 约 {{ readMinutes(a.summary || a.title) }} 分钟</span>
                  <span>👁 {{ a.viewCount }}</span>
                </div>
              </div>

              <div class="post-cover" :style="coverStyle(a)">
                {{ coverEmoji(a) }}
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
        </template>
      </div>

      <!-- ===== 侧栏 ===== -->
      <aside class="home-side">
        <!-- 分类 -->
        <section v-if="tags.length" class="widget">
          <h4>📂 分类</h4>
          <div class="widget-cats">
            <NuxtLink
              v-for="t in tags"
              :key="t"
              :to="`/?tag=${encodeURIComponent(t)}`"
              class="widget-cat"
            >
              <span>#{{ t }}</span>
              <span class="cnt">{{ tagCount(t) }}</span>
            </NuxtLink>
          </div>
        </section>

        <!-- 标签云 -->
        <section v-if="tags.length" class="widget">
          <h4>🏷️ 标签云</h4>
          <div>
            <NuxtLink
              v-for="t in tags"
              :key="t"
              :to="`/?tag=${encodeURIComponent(t)}`"
              class="cloud-tag"
            >
              {{ t }}
            </NuxtLink>
          </div>
        </section>

        <!-- 订阅 -->
        <section class="widget">
          <h4>📮 邮件订阅</h4>
          <p class="widget-sub">新文章发布时通知我（演示功能，暂未接入后端）。</p>
          <form class="widget-sub-input" @submit.prevent="onSubscribe">
            <input
              v-model="subEmail"
              type="email"
              class="form-input"
              placeholder="you@example.com"
            />
            <button type="submit" class="btn btn-primary">订阅</button>
          </form>
          <p v-if="subMsg" class="muted small" style="margin-top: 8px">
            {{ subMsg }}
          </p>
        </section>

        <!-- 关于 -->
        <section class="widget">
          <h4>ℹ️ 关于本站</h4>
          <p class="widget-sub">
            一个用来练习最新技术架构的个人博客。代码开源，文档齐全。
          </p>
          <NuxtLink to="/about" class="btn btn-ghost btn-sm">
            了解更多 →
          </NuxtLink>
        </section>
      </aside>
    </div>
  </div>
</template>

<script setup lang="ts">
const {data:site}=await useFetch('/console-data/site',{key:'site-config'})
import type { ArticleSummary, Page } from '~/types/article'
import { estimateReadMinutes } from '~/composables/useMarkdown'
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
const subEmail = ref('')
const subMsg = ref('')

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
const total = computed(() => data.value?.totalElements ?? 0)
const totalPages = computed(() => data.value?.totalPages ?? 0)
const tags = computed(() => tagData.value ?? [])

/**
 * Hero 上的三个数字。
 *
 * <p>文章数和标签数是真实数据；阅读量只能拿到当前页的，
 * 所以直接展示当前页合计（避免为了一个数字多打一次全表聚合接口）。
 */
const stats = computed(() => ({
  articles: total.value,
  views: articles.value.reduce((sum, a) => sum + a.viewCount, 0),
  tags: tags.value.length
}))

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

function onSubscribe() {
  subMsg.value = subEmail.value
    ? `已记录 ${subEmail.value}（演示，未真正订阅）`
    : '请输入邮箱地址'
}

/** 阅读时长估算（分钟） */
function readMinutes(content: string): number {
  return estimateReadMinutes(content)
}

/** 按索引轮换彩色标签，让列表视觉有节奏 */
function tagTone(i: number): string {
  const tones = ['tag-blue', 'tag-teal', 'tag-purple', 'tag-orange', 'tag-green']
  // 取模结果理论上不会越界，但 TS 的 noUncheckedIndexedAccess
  // 对数组索引一律返回 string | undefined，兜底给第一个色
  return tones[i % tones.length] ?? 'tag-blue'
}

/** 封面占位图：用 slug 做确定性哈希，同一篇文章每次颜色一致 */
function coverStyle(a: ArticleSummary) {
  let hash = 0
  for (let i = 0; i < a.slug.length; i++) {
    hash = (hash * 31 + a.slug.charCodeAt(i)) % 360
  }
  return {
    background: `linear-gradient(135deg, hsl(${hash} 55% 22%), hsl(${(hash + 40) % 360} 60% 38%))`
  }
}

const COVER_EMOJIS = ['🧬', '🚀', '📦', '🧪', '🔭', '⚗️', '🛠️', '💾', '🌐', '📐']

function coverEmoji(a: ArticleSummary): string {
  let hash = 0
  for (let i = 0; i < a.slug.length; i++) {
    hash = (hash * 33 + a.slug.charCodeAt(i)) % COVER_EMOJIS.length
  }
  return COVER_EMOJIS[hash] ?? '🌐'
}

/** 标签在当前页出现的次数（侧栏分类计数用） */
function tagCount(tag: string): number {
  return articles.value.filter((a) => a.tags.includes(tag)).length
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
