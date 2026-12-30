/**
 * 登录路由守卫。
 *
 * <p>用于「必须登录才能访问」的页面（写文章等）。
 * 管理员页面用的是更严格的 {@code admin.ts}。
 *
 * <h3>和 admin.ts 一样的取舍</h3>
 *
 * <p>SSR 阶段读不到 localStorage，所以服务端只在
 * 「连 cookie 都没有」时才拦，否则放行给客户端判断。这意味着：
 * <ul>
 *   <li>未登录用户直接访问 /write，会先看到页面框架再被跳走 —— 体验上有点闪</li>
 *   <li>已登录用户直接访问 /write，不会被误踢到登录页（见下）</li>
 *   <li>但这只是体验问题，安全由后端 401 保证</li>
 * </ul>
 *
 * <h3>时序坑：为什么不能无条件 302</h3>
 *
 * <p>cookie 是前端 JS 在 <code>useAuth().save()</code> 里写的，
 * 而 <code>onMounted</code> 里的 <code>restore()</code> 在路由中间件**之后**才跑。
 * 如果服务端一看到「SSR 没登录」就 302，已登录用户刷新 /write
 * 会被先踢到登录页、写完 cookie 再跳回来 —— 多绕一圈还很困惑。
 * 所以服务端只拦「连 cookie 都没有」的裸访问。
 *
 * @author nebula
 */
export default defineNuxtRouteMiddleware(async (to) => {
  // 服务端：只有连 cookie 都没有时才拦。
  //
  // 有 cookie 就放行，真正的登录态由客户端 restore 后判断——
  // 避免「cookie 写入晚于中间件」导致的误跳。
  //
  // 注意：cookie 只能证明「登录了」，不能证明角色；
  // 但这个中间件本来就只要求登录，角色由 admin.ts 管。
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
