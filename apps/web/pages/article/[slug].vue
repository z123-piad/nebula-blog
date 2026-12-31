<template>
  <div class="page">
    <!-- 阅读进度条 -->
    <div class="reading-progress" :style="{ width: `${progress * 100}%` }" />

    <!-- 加载中 -->
    <div v-if="pending" class="state">加载中…</div>

    <!-- 出错 / 404 -->
    <div v-else-if="error || !article" class="notice error">
      <h1>文章不存在</h1>
      <p class="muted">{{ error?.message || '这个地址下没有找到文章' }}</p>
      <p>
        <NuxtLink to="/" class="btn">← 返回首页</NuxtLink>
      </p>
    </div>

    <!-- 正常渲染 -->
    <div v-else class="article-layout">
      <article class="article-detail">
        <header class="detail-header">
          <div class="article-meta">
            <time>{{ formatDate(article.publishedAt) }}</time>
            <span class="dot">·</span>
            <span>{{ readMinutes }} 分钟阅读</span>
            <span class="dot">·</span>
            <span>{{ article.viewCount }} 次阅读</span>
          </div>

          <h1>{{ article.title }}</h1>
          <img v-if="article.cover" :src="article.cover" alt="" style="width:100%;max-height:420px;object-fit:cover;border-radius:14px">

          <p v-if="article.summary" class="detail-summary">
            {{ article.summary }}
          </p>

          <div v-if="article.tags.length" class="article-tags">
            <span v-for="t in article.tags" :key="t" class="badge">#{{ t }}</span>
          </div>
        </header>

        <!-- 目录（仅长文显示） -->
        <nav v-if="toc.length >= 3" class="toc">
          <div class="toc-title">目录</div>
          <ul>
            <li
              v-for="item in toc"
              :key="item.id"
              :class="{ 'toc-h3': item.level === 3 }"
            >
              <a :href="`#${item.id}`" @click.prevent="scrollTo(item.id)">
                {{ item.text }}
              </a>
            </li>
          </ul>
        </nav>

        <!-- Markdown 正文 -->
        <!-- eslint-disable-next-line vue/no-v-html -->
        <div ref="proseEl" class="prose" v-html="html" />

        <!-- 点赞 + 分享 -->
        <div class="detail-actions">
          <button
            class="like-btn"
            :class="{ liked: activity.liked }" :aria-pressed="activity.liked" :disabled="saving" aria-label="点赞"
            type="button"
            @click="toggleActivity('like')"
          >
            <span class="like-ico">{{ activity.liked ? '❤️' : '🤍' }}</span>
            <span>{{ activity.likes ?? '—' }}</span>
          </button>

          <button class="btn favorite" :aria-pressed="activity.favorite" :disabled="saving" @click="toggleActivity('favorite')">{{ activity.favorite?'★ 已收藏':'☆ 收藏' }}</button>
          <span v-if="activityError" role="alert">{{activityError}}</span>
          <div class="share-group">
            <button type="button" class="btn btn-sm" @click="copyLink" title="复制链接">
              🔗 复制链接
            </button>
            <button type="button" class="btn btn-sm" @click="openInNew" title="新窗口打开">
              ↗️ 新窗口
            </button>
          </div>
        </div>

        <!-- 上一篇 / 下一篇 -->
        <nav v-if="prevArticle || nextArticle" class="article-nav">
          <div class="nav-item">
            <template v-if="prevArticle">
              <span class="nav-label">← 上一篇</span>
              <NuxtLink :to="`/article/${prevArticle.slug}`">
                {{ prevArticle.title }}
              </NuxtLink>
            </template>
          </div>
          <div class="nav-item nav-item-right">
            <template v-if="nextArticle">
              <span class="nav-label">下一篇 →</span>
              <NuxtLink :to="`/article/${nextArticle.slug}`">
                {{ nextArticle.title }}
              </NuxtLink>
            </template>
          </div>
        </nav>

        <!-- 评论区 -->
        <CommentSection :slug="article.slug" />

        <footer class="detail-footer">
          <NuxtLink to="/" class="btn btn-ghost">← 返回首页</NuxtLink>
        </footer>

        <!-- 分享提示 -->
        <div class="share-toast" role="status"></div>
      </article>
    </div>
  </div>
</template>

<script setup lang="ts">
import {
  renderMarkdown,
  extractToc,
  estimateReadMinutes
} from '~/composables/useMarkdown'
import { useReadingProgress } from '~/composables/useReadingProgress'
import { authFetchOptions } from '~/composables/useApi'
import type { ArticleDetail, ArticleSummary } from '~/types/article'

const route = useRoute()
const slug = computed(() => route.params.slug as string)

const config = useRuntimeConfig()
const apiBase = (config.public.apiBase as string) || ''
const fetchBase = apiBase || undefined

// 同 index.vue：不给泛型会推成 {}，模板里取 title/summary/content 全报错
const { data, pending, error } = await useFetch<ArticleDetail>(
  `/api/articles/${slug.value}`,
  {
    key: `article-${slug.value}`,
    ...(fetchBase ? { baseURL: fetchBase } : {}),
    ...authFetchOptions()
  }
)

const article = computed(() => data.value ?? null)

// 拉邻近文章（上一篇/下一篇），失败不影响主流程。
// prevArticle/nextArticle 都是 null，类型标 null 而不是 any ——
// 用 any 的话模板里写错字段名编译器不会拦。
const { data: navData } = await useFetch<{
  prev: ArticleSummary | null
  next: ArticleSummary | null
}>(
  `/api/articles/${slug.value}/neighbors`,
  {
    key: `article-nav-${slug.value}`,
    ...(fetchBase ? { baseURL: fetchBase } : {}),
    ...authFetchOptions(),
    lazy: true,
    onResponseError: () => {}
  }
)

const prevArticle = computed(() => navData.value?.prev ?? null)
const nextArticle = computed(() => navData.value?.next ?? null)

// 标题用文章自己的标题
useHead({
  title: () => article.value?.title ?? '文章不存在',
  meta: [
    {
      name: 'description',
      content: () => article.value?.summary ?? ''
    },
    { property: 'og:type', content: 'article' },
    { property: 'og:title', content: () => article.value?.title ?? '' },
    { property: 'og:description', content: () => article.value?.summary ?? '' }
  ]
})

const html = computed(() => renderMarkdown(article.value?.content ?? ''))
const toc = computed(() => extractToc(article.value?.content ?? ''))
const readMinutes = computed(() => estimateReadMinutes(article.value?.content ?? ''))

const { progress } = useReadingProgress()

type Activity={likes:number|null,liked:boolean,favorite:boolean}
const {user}=useAuth()
const activity=ref<Activity>({likes:null,liked:false,favorite:false}),saving=ref(true),activityError=ref('')
let version=0
async function syncActivity(){
  const n=++version, key=encodeURIComponent(slug.value)
  saving.value=true;activityError.value=''
  try{
    const own=!!user.value
    const result=await request<Activity>(`/api/articles/${key}/activity`)
    if(n!==version)return
    activity.value=result
    if(own && await request<boolean>('/api/me/history-enabled') && n===version)
      await request(`/api/me/activity/history/${key}?active=true`,{method:'PUT'})
  }catch{if(n===version)activityError.value='互动状态更新失败'}finally{if(n===version)saving.value=false}
}
onMounted(()=>{if(article.value)syncActivity()})
watch(()=>user.value?.id,()=>{if(article.value)syncActivity()})
async function toggleActivity(kind:'like'|'favorite'){
  if(!user.value)return navigateTo('/login?redirect='+encodeURIComponent(route.fullPath))
  const active=kind==='like'?!activity.value.liked:!activity.value.favorite
  saving.value=true;activityError.value=''
  try{activity.value=await request<Activity>(`/api/me/activity/${kind}/${encodeURIComponent(slug.value)}?active=${active}`,{method:'PUT'})}
  catch{activityError.value='操作失败，请重试'}finally{saving.value=false}
}

function currentUrl(): string {
  if (!import.meta.client) return ''
  return window.location.href
}

async function copyLink() {
  if (!import.meta.client) return
  try {
    await navigator.clipboard.writeText(currentUrl())
    flash('链接已复制')
  } catch {
    flash('复制失败，请手动复制地址栏')
  }
}

function openInNew() {
  if (!import.meta.client) return
  window.open(currentUrl(), '_blank', 'noopener')
}

function flash(msg: string) {
  if (!import.meta.client) return
  // 复用页面上已有的临时提示机制：如果没有就用 alert 兜底
  const el = document.querySelector('.share-toast')
  if (el) {
    el.textContent = msg
    el.classList.add('show')
    setTimeout(() => el.classList.remove('show'), 2000)
  } else {
    alert(msg)
  }
}

const proseEl = ref<HTMLElement | null>(null)

/**
 * 给正文里的标题加上锚点 id，让目录能跳过去。
 *
 * marked 默认不生成 id（防 XSS），所以这里手动加。
 * 只在客户端执行，避免 SSR/客户端 DOM 不一致。
 */
onMounted(() => {
  if (!proseEl.value || !toc.value.length) return
  const headings = proseEl.value.querySelectorAll('h2, h3')
  const map = new Map<string, string>()
  toc.value.forEach((t) => map.set(t.text, t.id))

  headings.forEach((el) => {
    const text = el.textContent?.trim() ?? ''
    const id = map.get(text)
    if (id && !el.id) el.id = id
  })
})

function scrollTo(id: string) {
  if (!import.meta.client) return
  const el = document.getElementById(id)
  if (!el) return
  const top = el.getBoundingClientRect().top + window.scrollY - 70
  window.scrollTo({ top, behavior: 'smooth' })
}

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

<style scoped>
.detail-actions {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin: 22px 0 8px;
  padding-top: 18px;
  border-top: 1px dashed var(--color-border);
  flex-wrap: wrap;
}

.like-btn {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 8px 18px;
  border: 1px solid var(--color-border);
  border-radius: 999px;
  background: var(--color-surface);
  color: var(--color-text);
  font-size: 14px;
  cursor: pointer;
  transition: all 0.15s;
}

.like-btn:hover {
  border-color: var(--color-error, #e5484d);
  transform: translateY(-1px);
}

.like-btn.liked {
  background: #fff0f0;
  border-color: #f5a8a8;
}

.share-group {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}

.share-toast {
  position: fixed;
  left: 50%;
  bottom: 80px;
  transform: translateX(-50%) translateY(10px);
  background: #1c1b19;
  color: #fff;
  padding: 9px 18px;
  border-radius: 8px;
  font-size: 13px;
  opacity: 0;
  pointer-events: none;
  transition: all 0.25s;
  z-index: 999;
}

.share-toast.show {
  opacity: 1;
  transform: translateX(-50%) translateY(0);
}
</style>
