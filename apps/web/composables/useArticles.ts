/**
 * 文章 API 封装。
 *
 * <p>为什么不直接在页面里写 fetch：
 * <ul>
 *   <li>API 地址只在一处配置，改端口不用到处找</li>
 *   <li>错误处理统一，页面不用每个请求都 try/catch</li>
 *   <li>以后加鉴权、加 loading 状态，只改这里</li>
 * </ul>
 *
 * @author nebula
 */
import type { ArticleDetail, ArticleQuery, ArticleSummary, Page } from '~/types/article'

/** 后端地址，来自 nuxt.config.ts 的 runtimeConfig */
function apiBase(): string {
  const config = useRuntimeConfig()
  return config.public.apiBase as string
}

/** 统一的请求封装，抛出带状态码的错误 */
async function request<T>(path: string, options?: RequestInit): Promise<T> {
  const url = `${apiBase()}${path}`
  const res = await fetch(url, {
    headers: { 'Content-Type': 'application/json' },
    ...options
  })

  if (!res.ok) {
    // 后端返回的错误体是 { message, status, ... }
    let message = `请求失败 (${res.status})`
    try {
      const body = await res.json()
      if (body?.message) message = body.message
    } catch {
      // 忽略解析失败，用默认信息
    }
    throw new Error(message)
  }

  return res.json() as Promise<T>
}

/** 分页查询文章 */
export async function fetchArticles(query: ArticleQuery = {}): Promise<Page<ArticleSummary>> {
  const params = new URLSearchParams()
  if (query.page != null) params.set('page', String(query.page))
  if (query.size != null) params.set('size', String(query.size))
  if (query.keyword) params.set('keyword', query.keyword)
  if (query.tag) params.set('tag', query.tag)

  const qs = params.toString()
  return request<Page<ArticleSummary>>(`/api/articles${qs ? `?${qs}` : ''}`)
}

/** 获取文章详情 */
export async function fetchArticle(slug: string): Promise<ArticleDetail> {
  return request<ArticleDetail>(`/api/articles/${encodeURIComponent(slug)}`)
}

/** 获取所有标签 */
export async function fetchTags(): Promise<string[]> {
  return request<string[]>('/api/tags')
}

/** 新建文章 */
export async function createArticle(payload: {
  slug: string
  title: string
  summary?: string
  content: string
  tags?: string
  status?: 'DRAFT' | 'PUBLISHED'
}): Promise<ArticleDetail> {
  return request<ArticleDetail>('/api/articles', {
    method: 'POST',
    body: JSON.stringify(payload)
  })
}
