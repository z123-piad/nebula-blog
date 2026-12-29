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
 * 所以服务端直接放行（返回 nothing），
 * 真正的判断在客户端 —— 页面渲染后立刻校验并跳转。
 * 这是「客户端守卫」而不是「服务端守卫」，
 * 足够挡住误访问，真正的安全靠后端 403。
 *
 * <p>记住：前端守卫是体验优化，不是安全措施。
 * 后端的 {@code @RequireAdmin} 才是真正的防线。
 *
 * @author nebula
 */
export default defineNuxtRouteMiddleware(async (to) => {
  // 服务端：用 cookie 判断登录态，避免 SSR 渲染出管理员页面
  // 再跳走（用户会看到一闪而过的用户列表）。
  //
  // 注意：cookie 只能证明「登录了」，不能证明「是管理员」——
  // 角色在 localStorage 里，服务端读不到。
  // 所以这里只拦「未登录」，「非管理员」还是客户端拦。
  // 真正的安全靠后端 @RequireAdmin，前端守卫只是体验优化。
  if (import.meta.server) {
    const cookieToken = useRequestEvent?.()?.node?.req?.headers?.cookie
    if (!cookieToken?.includes('nebula_token=')) {
      return navigateTo(`/login?redirect=${encodeURIComponent(to.fullPath)}`)
    }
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
