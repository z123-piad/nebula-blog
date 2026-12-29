/**
 * 登录路由守卫。
 *
 * <p>用于「必须登录才能访问」的页面（写文章等）。
 * 管理员页面用的是更严格的 {@code admin.ts}。
 *
 * <h3>和 admin.ts 一样的取舍</h3>
 *
 * <p>SSR 阶段读不到 localStorage，所以服务端放行，
 * 真正判断在客户端。这意味着：
 * <ul>
 *   <li>未登录用户直接访问 /write，会先看到页面框架再被跳走 —— 体验上有点闪</li>
 *   <li>但这只是体验问题，安全由后端 401 保证</li>
 * </ul>
 *
 * <p>要消除闪烁，得把登录态放到 Cookie 里让服务端也能读 ——
 * 那就回到 CSRF 的问题了。权衡后接受这点闪烁。
 *
 * @author nebula
 */
export default defineNuxtRouteMiddleware(async (to) => {
  // 服务端：读不到 localStorage 里的 token，
  // 但 cookie 是有的 —— 用它判断，避免把「没登录」的页面
  // 先渲染出来再跳走（用户会看到一闪而过的页面内容）。
  if (import.meta.server) {
    const cookieToken = useRequestEvent?.()?.node?.req?.headers?.cookie
    if (!cookieToken?.includes('nebula_token=')) {
      return navigateTo(`/login?redirect=${encodeURIComponent(to.fullPath)}`)
    }
    return
  }

  const { isLoggedIn } = useAuth()

  if (!isLoggedIn.value) {
    // 带上回跳地址，登录后回到原页面而不是首页
    return navigateTo(`/login?redirect=${encodeURIComponent(to.fullPath)}`)
  }
})
