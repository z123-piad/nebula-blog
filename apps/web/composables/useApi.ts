/**
 * 统一的 API 请求封装。
 *
 * <h3>为什么单独抽一层</h3>
 *
 * <p>加了登录之后，每个请求都要做三件事：
 * <ol>
 *   <li>带上 Authorization 头</li>
 *   <li>解析后端的统一错误格式</li>
 *   <li>401 时跳登录页</li>
 * </ol>
 * 这三件事散在每个页面里 = 改一次要改 N 次，而且容易漏。
 *
 * <h3>为什么不直接改 useArticles.ts</h3>
 *
 * <p>useArticles 只管文章，authApi 只管认证，adminApi 只管管理后台。
 * 分开是为了职责清晰 —— 但它们共用底层的 {@code request()}。
 * 这就是「分层」：上层分业务，下层共基建。
 *
 * @author nebula
 */
import type {
  AuthResponse,
  AuthUser,
  LoginPayload,
  RegisterPayload
} from '~/types/auth'
import type { CommentItem, CommentPayload } from '~/types/comment'
import type {
  AdminComment,
  Dashboard
} from '~/types/admin'
import type {
  ArticleDetail,
  ArticleStatus,
  ArticleSummary,
  Page
} from '~/types/article'
import type {
  ProfileResponse,
  ProfileUpdatePayload,
  ChangePasswordPayload
} from '~/types/me'

/** 后端地址，来自 nuxt.config.ts 的 runtimeConfig */
function apiBase(): string {
  const config = useRuntimeConfig()
  return config.public.apiBase as string
}

/** 取当前 token（避免 useAuth 循环依赖，直接读 useState） */
function currentToken(): string | null {
  return useState<string | null>('auth-token', () => null).value
}

/**
 * 401 时的处理：清掉本地登录态并跳登录页。
 *
 * <p>单独抽出来，useApi 的 request() 和 authFetchOptions() 共用，
 * 保证两条请求路径的行为一致。将来加「token 静默刷新」也只改这里。
 */
function onUnauthorized() {
  useState<string | null>('auth-token', () => null).value = null
  useState<AuthUser | null>('auth-user', () => null).value = null
  if (import.meta.client) {
    localStorage.removeItem('nebula_token')
    localStorage.removeItem('nebula_user')
    // 只在当前不在登录页时才跳，避免 /login → /login 循环
    if (window.location.pathname !== '/login') {
      navigateTo('/login')
    }
  }
}

/**
 * 统一请求。
 *
 * <p>同时导出为 {@code request()}，供 useArticles 等旧模块复用。
 *
 * @throws Error 带状态码的错误，message 是后端返回的可读信息
 */
export async function request<T>(path: string, options: RequestInit = {}): Promise<T> {
  const url = `${apiBase()}${path}`

  // 合并 headers：先放 Content-Type，再放调用方传的（可能覆盖）
  const headers: Record<string, string> = {
    'Content-Type': 'application/json',
    ...(options.headers as Record<string, string> | undefined)
  }

  // 有 token 就带上
  const token = currentToken()
  if (token) {
    headers['Authorization'] = `Bearer ${token}`
  }

  let res: Response
  try {
    res = await fetch(url, { ...options, headers })
  } catch {
    // 网络层错误（断网、后端没起）—— 和 HTTP 错误分开处理
    throw new Error('网络连接失败，请检查后端服务是否已启动')
  }

  // 401：登录态失效，清掉并跳登录页
  if (res.status === 401 && path !== '/api/auth/login') {
    onUnauthorized()
    throw new Error('登录已过期，请重新登录')
  }

  // 204 No Content（登出、删除）：没有 body
  if (res.status === 204) {
    return undefined as T
  }

  if (!res.ok) {
    let message = `请求失败 (${res.status})`
    try {
      const body = await res.json()
      if (body?.message) message = body.message
      // 参数校验错误：拼出字段级信息，方便定位
      if (body?.details) {
        const parts = Object.entries(body.details as Record<string, string>)
          .map(([k, v]) => `${k}: ${v}`)
        if (parts.length) message = `${message}（${parts.join('；')}）`
      }
    } catch {
      // 解析失败就用默认信息
    }
    throw Object.assign(new Error(message), {status:res.status})
  }

  return res.json() as Promise<T>
}

// ---- 对外暴露的 API ----

/** 文章 API（保持原有导出，页面不用改） */
export const articlesApi = {
  list: (qs = '') =>
    request<import('~/types/article').Page<import('~/types/article').ArticleSummary>>(
      `/api/articles${qs}`
    ),
  detail: (slug: string) =>
    request<import('~/types/article').ArticleDetail>(
      `/api/articles/${encodeURIComponent(slug)}`
    ),
  neighbors: (slug: string) =>
    request<{ prev: unknown; next: unknown }>(
      `/api/articles/${encodeURIComponent(slug)}/neighbors`
    ),
  tags: () => request<string[]>('/api/tags'),
  create: (payload: unknown) =>
    request<import('~/types/article').ArticleDetail>('/api/articles', {
      method: 'POST',
      body: JSON.stringify(payload)
    }),
  update: (slug: string, payload: unknown) =>
    request<import('~/types/article').ArticleDetail>(
      `/api/articles/${encodeURIComponent(slug)}`,
      { method: 'PUT', body: JSON.stringify(payload) }
    ),
  remove: (slug: string) =>
    request<void>(`/api/articles/${encodeURIComponent(slug)}`, {
      method: 'DELETE'
    })
}

/** 分类 API */
export const categoriesApi = {
  /** 全部分类 + 文章计数（侧栏/分类列表用） */
  list: () =>
    request<import('~/types/category').Category[]>(`/api/categories`),
  /** 单个分类（分类页头用） */
  detail: (slug: string) =>
    request<import('~/types/category').Category>(
      `/api/categories/${encodeURIComponent(slug)}`
    )
}

/** 友链 API（前台，只返回已展示的） */
export const friendLinksApi = {
  list: () =>
    request<import('~/types/category').FriendLink[]>(`/api/friend-links`)
}

/** 管理端：分类管理 */
export const adminCategoriesApi = {
  list: () =>
    request<import('~/types/category').Category[]>('/api/admin/categories'),
  create: (payload: unknown) =>
    request<import('~/types/category').Category>('/api/admin/categories', {
      method: 'POST',
      body: JSON.stringify(payload)
    }),
  update: (id: number, payload: unknown) =>
    request<import('~/types/category').Category>(
      `/api/admin/categories/${id}`,
      { method: 'PUT', body: JSON.stringify(payload) }
    ),
  remove: (id: number) =>
    request<void>(`/api/admin/categories/${id}`, { method: 'DELETE' })
}

/** 管理端：友链管理 */
export const adminFriendLinksApi = {
  list: () =>
    request<import('~/types/category').FriendLink[]>('/api/admin/friend-links'),
  create: (payload: unknown) =>
    request<import('~/types/category').FriendLink>('/api/admin/friend-links', {
      method: 'POST',
      body: JSON.stringify(payload)
    }),
  update: (id: number, payload: unknown) =>
    request<import('~/types/category').FriendLink>(
      `/api/admin/friend-links/${id}`,
      { method: 'PUT', body: JSON.stringify(payload) }
    ),
  remove: (id: number) =>
    request<void>(`/api/admin/friend-links/${id}`, { method: 'DELETE' }),
  approve: (id: number) =>
    request<import('~/types/category').FriendLink>(
      `/api/admin/friend-links/${id}/approve`,
      { method: 'POST' }
    ),
  reject: (id: number) =>
    request<import('~/types/category').FriendLink>(
      `/api/admin/friend-links/${id}/reject`,
      { method: 'POST' }
    )
}

/**
 * useFetch 用的请求选项。
 *
 * <p>Nuxt 的 useFetch 不走我们封装的 request()，
 * 所以登录态要在这里注入 —— 通过 onRequest 钩子，
 * 每次请求发出的瞬间读取 token（不能在初始化时缓存，
 * 否则登录后发起的请求还用着空 token）。
 *
 * <p>用法：
 * <pre>
 * useFetch('/api/articles', { ...authFetchOptions() })
 * </pre>
 *
 * @author nebula
 */
export function authFetchOptions(): Record<string, unknown> {
  const token = useState<string | null>('auth-token', () => null)

  return {
    onRequest({ options }: { options: { headers?: unknown } }) {
      if (!token.value) return
      const headers = new Headers(options.headers as HeadersInit | undefined)
      headers.set('Authorization', `Bearer ${token.value}`)
      options.headers = headers
    },
    onResponseError({ response }: { response: { status: number } }) {
      // token 过期：清掉本地状态，跳登录页
      if (response.status === 401) {
        onUnauthorized()
      }
    }
  }
}

/** 认证 API */
export const authApi = {
  register: (payload: RegisterPayload, headers?: Record<string,string>) =>
    request<AuthResponse>('/api/auth/register', {
      headers,
      method: 'POST',
      body: JSON.stringify(payload)
    }),
  login: (payload: LoginPayload, headers?: Record<string,string>) =>
    request<AuthResponse>('/api/auth/login', {
      headers,
      method: 'POST',
      body: JSON.stringify(payload)
    }),
  me: () => request<{ user: AuthUser }>('/api/auth/me'),
  logout: () => request<void>('/api/auth/logout', { method: 'POST' }),
  /** 获取飞书授权页 URL（后端生成，含一次性 state） */
  feishuAuthorize: () => request<{ url: string }>('/api/auth/feishu/authorize'),
  /** 飞书登录是否已在后端配置（没配置时隐藏按钮） */
  feishuEnabled: () => request<{ enabled: boolean }>('/api/auth/feishu/enabled')
}

/** 管理后台 API */
export const adminApi = {
  users: (page = 0, size = 20) =>
    request<import('~/types/article').Page<AuthUser>>(
      `/api/admin/users?page=${page}&size=${size}`
    ),
  changeRole: (id: number, role: 'USER' | 'ADMIN') =>
    request<AuthUser>(`/api/admin/users/${id}/role`, {
      method: 'PUT',
      body: JSON.stringify({ role })
    }),
  changeEnabled: (id: number, enabled: boolean) =>
    request<AuthUser>(`/api/admin/users/${id}/enabled`, {
      method: 'PUT',
      body: JSON.stringify({ enabled })
    }),
  remove: (id: number) =>
    request<void>(`/api/admin/users/${id}`, { method: 'DELETE' })
}

/**
 * 管理后台 API —— 数据看板。
 *
 * <p>和上面的用户管理分开：它们是不同的业务域，
 * 放一起会让 adminApi 越长越长。将来加别的管理功能同理。
 */
export const dashboardApi = {
  /** 首页看板：各项统计 + 热门文章 + 最新评论 + 标签云 */
  overview: () => request<Dashboard>('/api/admin/dashboard')
}

/**
 * 管理后台 API —— 文章管理。
 *
 * <p>和前台 {@link articlesApi} 的区别：前台只返回已发布，
 * 管理端能看到草稿、能按状态筛选、能拿到正文。
 */
export const adminArticlesApi = {
  /** 文章总览（含草稿），按更新时间倒序 */
  list: (page = 0, size = 20, status?: ArticleStatus | null) => {
    const params = new URLSearchParams({
      page: String(page),
      size: String(size)
    })
    // status 为 null/undefined 时不过滤，由后端返回全部
    if (status) params.set('status', status)
    return request<Page<import('~/types/article').ArticleSummary>>(
      `/api/admin/articles?${params.toString()}`
    )
  },
  /** 单篇文章详情（含正文，草稿也能查） */
  detail: (slug: string) =>
    request<ArticleDetail>(
      `/api/admin/articles/${encodeURIComponent(slug)}`
    ),
  /** 移入回收站，保留评论 */
  remove: (slug: string) =>
    request<void>(`/api/admin/articles/${encodeURIComponent(slug)}`, {
      method: 'DELETE'
    })
}

/** 管理后台回收站 */
export const adminTrashApi = {
  /** 回收站文章，按删除时间倒序分页 */
  list: (page = 0, size = 20) =>
    request<Page<import('~/types/article').ArticleSummary>>(
      `/api/admin/trash?page=${page}&size=${size}`
    ),
  /** 恢复文章 */
  restore: (slug: string) =>
    request<void>(`/api/admin/trash/${encodeURIComponent(slug)}/restore`, {
      method: 'POST'
    }),
  /** 永久删除文章及其评论 */
  purge: (slug: string) =>
    request<void>(`/api/admin/trash/${encodeURIComponent(slug)}`, {
      method: 'DELETE'
    })
}

/** 管理后台 API —— 评论管理 */
export const adminCommentsApi = {
  /** 全站评论流，按主评论分页 */
  list: (page = 0, size = 20, articleId?: number) => {
    const params = new URLSearchParams({
      page: String(page),
      size: String(size)
    })
    if (articleId != null) params.set('articleId', String(articleId))
    return request<Page<AdminComment>>(
      `/api/admin/comments?${params.toString()}`
    )
  }
}

/** 评论 API（前台视角，按文章查） */
export const commentApi = {
  /** 列出某篇文章的评论（主评论带回复） */
  list: (slug: string) =>
    request<CommentItem[]>(
      `/api/articles/${encodeURIComponent(slug)}/comments`
    ),
  /** 发表评论（主评论不传 parentId，回复传父评论 id） */
  create: (slug: string, payload: CommentPayload) =>
    request<CommentItem>(
      `/api/articles/${encodeURIComponent(slug)}/comments`,
      { method: 'POST', body: JSON.stringify(payload) }
    ),
  /** 删除评论（作者本人或管理员） */
  remove: (id: number) =>
    request<void>(`/api/comments/${id}`, { method: 'DELETE' })
}

/**
 * 「我的」API —— 个人中心。
 *
 * <p>和 {@link adminApi} 的区别：那边是「站长看别人」，
 * 这边是「用户看自己」。后端路径是 /api/me，
 * 操作对象永远是当前登录者，不带 id。
 */
export const meApi = {
  /** 当前用户资料（含 bio / avatarUrl） */
  profile: () => request<ProfileResponse>('/api/me'),
  /** 修改个人资料：传 null 的字段不改，传空串则清空 */
  updateProfile: (payload: ProfileUpdatePayload) =>
    request<ProfileResponse>('/api/me', {
      method: 'PUT',
      body: JSON.stringify(payload)
    }),
  /** 修改密码：旧密码错返回 401，成功 204 */
  changePassword: (payload: ChangePasswordPayload) =>
    request<void>('/api/me/password', {
      method: 'PUT',
      body: JSON.stringify(payload)
    }),
  /** 我写的文章（含草稿），按更新时间倒序 */
  articles: (page = 0, size = 20) =>
    request<Page<ArticleSummary>>(
      `/api/me/articles?page=${page}&size=${size}`
    )
}
