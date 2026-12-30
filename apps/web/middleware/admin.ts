/**
 * 管理员路由守卫。
 *
 * <h3>为什么放在 middleware 而不是页面里判断</h3>
 *
 * <p>如果每个管理页面都写一遍「不是管理员就跳走」，
 * 加页面就抄一遍，漏一个就裸奔。中间件是 Nuxt 的路由级拦截，
 * 在页面渲染前执行，声明一次全局生效。
 *
 * <h3>为什么用 client-only 的写法</h3>
 *
 * <p>SSR 阶段没有 localStorage，读不到登录态。
 * 所以服务端只在「确实连 cookie 都没有」时才拦；
 * 一旦 cookie 在，就放行给客户端判断 —— 否则会踩时序坑（见下）。
 *
 * <p>这是「客户端守卫」而不是「服务端守卫」，
 * 足够挡住误访问，真正的安全靠后端 403。
 *
 * <h3>时序坑：为什么不能无条件 302</h3>
 *
 * <p>cookie 是前端 JS 在 <code>useAuth().save()</code> 里写的，
 * 而 <code>onMounted</code> 里的 <code>restore()</code> 在路由中间件**之后**才跑。
 * 如果服务端一看到「SSR 没登录」就 302，那么：
 *
 * <pre>
 * 浏览器直接访问 /admin/users（或刷新页面）
 *   → SSR 中间件跑（此时 cookie 还没写）
 *   → 302 到 /login          ← 用户明明已登录却被踢走
 *   → 登录页 onMounted 写 cookie
 *   → 跳回 /admin/users
 *   → SSR 中间件这次看到 cookie → 正常
 * </pre>
 *
 * <p>结果就是「登录了也打不开，多跳一次登录页」。
 * 所以服务端只拦「连 cookie 都没有」的裸访问；
 * 有 cookie 就放行，真正的登录态和角色由客户端 restore 后判断。
 *
 * <p>安全上没有削弱：后端 <code>@RequireAdmin</code> 才是防线，
 * 前端守卫只是体验优化。
 *
 * @author nebula
 */
export default defineNuxtRouteMiddleware(async (to) => {
  // 服务端：只有连 cookie 都没有时才拦。
  //
  // 注意：cookie 只能证明「登录了」，不能证明「是管理员」——
  // 角色在 localStorage 里，服务端读不到。
  // 所以这里只拦「未登录」，「非管理员」还是客户端拦。
  // 真正的安全靠后端 @RequireAdmin，前端守卫只是体验优化。
  //
  // 反过来也不能在服务端放行「有 cookie 但已过期」的情况——
  // 那种情况客户端 restore 后会发现 token 无效，refresh 会清掉并跳走。
  if (import.meta.server) {
    const cookieToken = useRequestEvent?.()?.node?.req?.headers?.cookie
    if (!cookieToken?.includes('nebula_token=')) {
      return navigateTo(`/login?redirect=${encodeURIComponent(to.fullPath)}`)
    }
    // 有 cookie：放行给客户端判断，避免时序导致的误跳
    return
  }

  const { isLoggedIn, isAdmin } = useAuth()

  // 没登录 → 去登录页，并带上回跳地址
  if (!isLoggedIn.value) {
    return navigateTo(`/login?redirect=${encodeURIComponent(to.fullPath)}`)
  }

  // 登录了但不是管理员 → 回首页
  if (!isAdmin.value) {
    return navigateTo('/')
  }
})
