<template>
  <div class="page auth-page">
    <div class="card auth-card">
      <h1>飞书登录中…</h1>
      <p class="muted">正在完成身份验证，请稍候</p>

      <div v-if="error" class="notice error">
        {{ error }}
        <p class="muted small" style="margin-top: 8px">
          <NuxtLink to="/login" class="link">返回登录页</NuxtLink>
        </p>
      </div>

      <div v-else class="state">处理中…</div>
    </div>
  </div>
</template>

<script setup lang="ts">
/**
 * 飞书登录回调页。
 *
 * <h3>流程</h3>
 *
 * <ol>
 *   <li>飞书授权完成后 302 到本页，URL 带 token 和 user</li>
 *   <li>本页读取 token，存进 localStorage + cookie</li>
 *   <li>立刻用 history.replaceState 清掉 URL 里的 token ——
 *       否则 token 会留在浏览器历史和地址栏里</li>
 *   <li>跳回首页（或 redirect 参数指定的页面）</li>
 * </ol>
 *
 * <h3>为什么 token 要立刻从 URL 清掉</h3>
 *
 * <p>URL 会被记录进浏览器历史、可能通过 Referer 头泄露给第三方、
 * 还可能被截图/分享带出去。token 是长期凭证（7 天），
 * 必须在拿到的瞬间就从可见位置移除。
 *
 * <p>用 {@code history.replaceState} 而不是 {@code location.replace}：
 * 前者不产生新的历史记录，也不触发页面重新加载。
 *
 * @author nebula
 */
useHead({ title: '飞书登录' })

const { save } = useAuth()
const route = useRoute()

const error = ref('')

onMounted(() => {
  // 后端失败时重定向到 /login?error=xxx，不带 token
  const errParam = typeof route.query.error === 'string' ? route.query.error : ''
  const token = typeof route.query.token === 'string' ? route.query.token : ''

  if (errParam) {
    error.value = errParam
    return
  }

  if (!token) {
    error.value = '登录凭证缺失，请重试'
    return
  }

  try {
    // user 参数是后端拼的 JSON 字符串
    const userRaw = typeof route.query.user === 'string' ? route.query.user : ''
    const user = userRaw ? JSON.parse(userRaw) : null
    if (!user) {
      error.value = '用户信息缺失，请重试'
      return
    }

    save(token, user)

    // 立刻清掉 URL 里的 token —— 不留在历史和地址栏
    if (import.meta.client) {
      history.replaceState(null, '', window.location.pathname)
    }

    // 回原页面（如果有 redirect），否则回首页
    const redirect = typeof route.query.redirect === 'string'
      ? route.query.redirect
      : '/'
    const adminReturn = sessionStorage.getItem("nebula-admin-return")
    sessionStorage.removeItem("nebula-admin-return")
    navigateTo(adminReturn === "/admin" ? "/admin" : redirect)
  } catch {
    error.value = '登录信息解析失败，请重试'
  }
})
</script>
