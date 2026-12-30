/**
 * 认证状态管理。
 *
 * <h3>为什么 token 存 localStorage</h3>
 *
 * <table>
 *   <tr><th></th><th>localStorage</th><th>Cookie</th></tr>
 *   <tr><td>CSRF</td><td>免疫（不自动带上）</td><td>需要额外防护</td></tr>
 *   <tr><td>XSS</td><td>能被 JS 读到</td><td>能被 JS 读到（除非 HttpOnly）</td></tr>
 *   <tr><td>跨端复用</td><td>简单</td><td>麻烦</td></tr>
 * </table>
 *
 * <p>两者都挡不住 XSS，所以真正的防线是「不渲染用户输入的原始 HTML」
 * （Markdown 渲染时已经做了转义）。localStorage 换来的是免 CSRF，
 * 对前后端分离 + 多端的架构更合适。
 *
 * <h3>为什么要单独一个 composable</h3>
 *
 * <p>登录状态被导航栏、写文章页、管理后台、请求拦截器四处用。
 * 散在各处会导致「改了登录逻辑要改四个地方」，而且状态不同步。
 *
 * @author nebula
 */
import type { AuthUser, LoginPayload, RegisterPayload } from '~/types/auth'
import { authApi } from '~/composables/useApi'

/** token 的 localStorage key */
const TOKEN_KEY = 'nebula_token'
/** 用户信息的 localStorage key（减少一次 /me 请求） */
const USER_KEY = 'nebula_user'
/**
 * token 的 cookie 名。
 *
 * <p>localStorage 服务端读不到，导致「必须登录」的页面
 * 在 SSR 阶段会先渲染出来再被跳走（用户看到一闪而过的内容）。
 * 多写一份到 cookie，服务端中间件就能直接拦。
 *
 * <p>为什么不用 cookie 替代 localStorage：
 * Cookie 会自动随请求发送，有 CSRF 风险；localStorage 不会。
 * 所以这里只是「多一份副本给服务端读」，
 * 仍然不是认证凭据的唯一来源，也不是 HttpOnly ——
 * 前端 JS 还是要能读到它（用于发 Authorization 头）。
 */
const TOKEN_COOKIE = 'nebula_token'
/** cookie 有效期，和后端 JWT 一致（7 天） */
const TOKEN_COOKIE_MAX_AGE = 60 * 60 * 24 * 7

export function useAuth() {
  // useState 是 Nuxt 的响应式全局状态，SSR 安全（不会把服务端状态串给用户）
  const token = useState<string | null>('auth-token', () => null)
  const user = useState<AuthUser | null>('auth-user', () => null)

  /** 是否已登录 */
  const isLoggedIn = computed(() => !!token.value && !!user.value)

  /** 是否管理员 */
  const isAdmin = computed(() => user.value?.role === 'ADMIN')

  /**
   * 从 localStorage 恢复登录态。
   *
   * <p>在 app.vue 的 onMounted 里调一次。
   * 放在 onMounted 而不是 setup 里，是因为 SSR 阶段没有 localStorage，
   * 直接访问会报错（也叫 hydration mismatch）。
   */
  function restore() {
    if (import.meta.server) return
    try {
      token.value = localStorage.getItem(TOKEN_KEY)
      const raw = localStorage.getItem(USER_KEY)
      user.value = raw ? JSON.parse(raw) : null
    } catch {
      // localStorage 被禁用或数据损坏，当作未登录
      clear()
    }
  }

  /** 保存登录态 */
  function save(newToken: string, newUser: AuthUser) {
    token.value = newToken
    user.value = newUser
    if (import.meta.client) {
      localStorage.setItem(TOKEN_KEY, newToken)
      localStorage.setItem(USER_KEY, JSON.stringify(newUser))
      // 同步一份到 cookie，服务端中间件才能读到
      document.cookie = `${TOKEN_COOKIE}=${encodeURIComponent(newToken)}; path=/; max-age=${TOKEN_COOKIE_MAX_AGE}; SameSite=Lax`
    }
  }

  /** 清除登录态 */
  function clear() {
    token.value = null
    user.value = null
    if (import.meta.client) {
      localStorage.removeItem(TOKEN_KEY)
      localStorage.removeItem(USER_KEY)
      document.cookie = `${TOKEN_COOKIE}=; path=/; max-age=0`
    }
  }

  /**
   * 注册。
   *
   * <p>注册成功后直接进入登录态 —— 后端注册接口返回 token，
   * 前端不用再发一次登录请求，少一次网络往返。
   */
  async function register(payload: RegisterPayload, headers?: Record<string,string>) {
    const res = await authApi.register(payload, headers)
    save(res.token, res.user)
    return res.user
  }

  /**
   * 登录。
   */
  async function login(payload: LoginPayload, headers?: Record<string,string>) {
    const res = await authApi.login(payload, headers)
    save(res.token, res.user)
    return res.user
  }

  /**
   * 登出。
   *
   * <p>JWT 无状态，服务端不存 session，所以登出 = 删本地 token。
   * 后端的 /logout 接口保留着，将来加 token 黑名单时在这里调。
   */
  async function logout() {
    clear()
    await navigateTo('/login')
  }

  /**
   * 恢复用户信息。
   *
   * <p>页面刷新后 token 还在，但要确认它没过期 ——
   * 调 /me，401 就说明过期了，清掉。
   */
  async function refresh() {
    const previous = token.value
    if (!previous) return
    try {
      const res = await authApi.me()
      if (token.value !== previous) return
      user.value = res.user
      if (import.meta.client) {
        localStorage.setItem(USER_KEY, JSON.stringify(res.user))
      }
    } catch (error) {
      // 页面跳转可能取消正在进行的请求。只有明确的鉴权失败才清除本地凭据。
      const status = (error as {status?:number}).status
      if (previous === token.value && (status === 401 || status === 403)) clear()
    }
  }

  return {
    token,
    user,
    isLoggedIn,
    isAdmin,
    restore,
    save,
    clear,
    register,
    login,
    logout,
    refresh
  }
}
