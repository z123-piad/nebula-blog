export default defineNuxtRouteMiddleware(async (to) => {
  // SSR 只检查登录标记，接口访问权限由后端判断。
  if (import.meta.server) {
    const cookieToken = useRequestEvent?.()?.node?.req?.headers?.cookie
    if (!cookieToken?.includes('nebula_token=')) {
      return navigateTo(`/login?redirect=${encodeURIComponent(to.fullPath)}`)
    }
    // 有 cookie：放行给客户端判断，避免时序导致的误跳
    return
  }

  const { isLoggedIn, user, restore, refresh } = useAuth()
  // 首次加载时路由守卫早于 app.vue 的 onMounted 执行。
  if (!isLoggedIn.value) restore()

  // 没登录 → 去登录页，并带上回跳地址
  if (!isLoggedIn.value) {
    return navigateTo(`/login?redirect=${encodeURIComponent(to.fullPath)}`)
  }

  await refresh()
  if (!isLoggedIn.value) return navigateTo(`/login?redirect=${encodeURIComponent(to.fullPath)}`)
  if (!canVisit(user.value?.role,to.path)) return navigateTo(consoleHome(user.value?.role))
})
