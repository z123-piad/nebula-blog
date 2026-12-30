export default defineNuxtRouteMiddleware(async (to) => {
  // SSR 只检查登录标记，接口访问权限由后端判断。
  if (import.meta.server) {
    const cookieToken = useRequestEvent?.()?.node?.req?.headers?.cookie
    if (!cookieToken?.includes('nebula_token=')) {
      return navigateTo(`/login?redirect=${encodeURIComponent(to.fullPath)}`)
    }
    return
  }

  const { isLoggedIn, restore } = useAuth()
  // 首次加载时路由守卫早于 app.vue 的 onMounted 执行。
  if (!isLoggedIn.value) restore()

  if (!isLoggedIn.value) {
    // 带上回跳地址，登录后回到原页面而不是首页
    return navigateTo(`/login?redirect=${encodeURIComponent(to.fullPath)}`)
  }
})
