<template>
  <div class="page auth-page" :class="{consoleLogin:adminLogin}">
    <div v-if="adminLogin" class="intro"><img src="/nebula-192.png" width="58" alt=""><h2>Nebula Blog</h2><p>管理控制台</p><p>撰写文章 · 管理读者 · 查看访问趋势</p><NuxtLink to="/">← 返回博客前台</NuxtLink></div>
    <div class="card auth-card">
      <h1>{{adminLogin?'管理后台登录':'登录'}}</h1>
      <p class="muted">{{adminLogin?'请使用管理员账号登录':'登录后可以写文章、管理内容'}}</p>

      <!-- 错误提示 -->
      <div v-if="error" class="notice error">{{ error }}</div>
      <!-- 成功提示（从注册页跳过来时） -->
      <div v-if="notice" class="notice success">{{ notice }}</div>

      <form class="form" @submit.prevent="onSubmit">
        <div class="field">
          <label class="form-label" for="username">用户名</label>
          <input
            id="username"
            v-model="form.username"
            class="form-input"
            type="text"
            autocomplete="username"
            required
            placeholder="你的登录名"
          >
        </div>

        <div class="field">
          <label class="form-label" for="password">密码</label>
          <input
            id="password"
            v-model="form.password"
            class="form-input"
            type="password"
            autocomplete="current-password"
            required
            placeholder="密码"
          >
        </div>

        <AccountChallenge v-if="needChallenge" ref="challenge" />
        <div class="actions">
          <button class="btn btn-primary" type="submit" :disabled="loading">
            {{ loading ? '登录中…' : '登录' }}
          </button>
          <NuxtLink to="/register" class="link">还没有账号？去注册</NuxtLink>
        </div>
      </form>

      <!-- 第三方登录（飞书配置了才显示） -->
      <template v-if="feishuEnabled">
        <div class="divider"><span>或</span></div>
        <button
          class="btn btn-feishu"
          type="button"
          :disabled="feishuLoading"
          @click="onFeishuLogin"
        >
          {{ feishuLoading ? '跳转中…' : '使用飞书登录' }}
        </button>
      </template>
    </div>
  </div>
</template>

<script setup lang="ts">
useHead({ title: '登录' })

const { login, isLoggedIn } = useAuth()
const route = useRoute()
const adminLogin=computed(()=>String(route.query.redirect||'').startsWith('/admin'))

const form = reactive({
  username: '',
  password: ''
})

const challenge=ref<{headers:()=>Record<string,string>,renew:()=>Promise<void>}>()
const needChallenge=ref(false)
const loading = ref(false)
const error = ref('')
const notice = ref('')

// 已经登录了就不用看这个页。
//
// ⚠️ 必须保留 redirect 参数：
// 用户带着 /login?redirect=/admin/users 进来时，可能是因为
// SSR 中间件先把他踢到了登录页（cookie 还没写上）。这时直接
// navigateTo('/') 会把回跳地址丢掉，登录完就回不到原页面了。
// 所以「已登录」也要先回 redirect。
if (import.meta.client && isLoggedIn.value) {
  const back = typeof route.query.redirect === 'string' ? route.query.redirect : '/'
  await navigateTo(back)
}

// 从注册页跳过来时带的提示
if (route.query.registered === '1') {
  notice.value = '注册成功，请登录'
}

// 飞书登录：后端没配置时隐藏按钮
const feishuEnabled = ref(false)
const feishuLoading = ref(false)

onMounted(async () => {
  // 后端返回 error 参数时（飞书授权失败重定向回来）展示
  const err = typeof route.query.error === 'string' ? route.query.error : ''
  if (err) error.value = err

  // 探测飞书登录是否可用（失败当不可用，不影响密码登录）
  // apiBase 为空时拼成相对路径，经 dev proxy 转发到后端
  try {
    const config = useRuntimeConfig()
    const base = (config.public.apiBase as string) || ''
    const res = await $fetch<{ enabled: boolean }>(
      `${base}/api/auth/feishu/enabled`
    )
    feishuEnabled.value = res.enabled
  } catch {
    feishuEnabled.value = false
  }
})

/** 跳转飞书授权页 */
async function onFeishuLogin() {
  feishuLoading.value = true
  error.value = ''
  try {
    const config = useRuntimeConfig()
    const base = (config.public.apiBase as string) || ''
    const res = await $fetch<{ url: string }>(
      `${base}/api/auth/feishu/authorize`
    )
    if (adminLogin.value) sessionStorage.setItem("nebula-admin-return", "/admin")
    else sessionStorage.removeItem("nebula-admin-return")
    window.location.href = res.url
  } catch (e) {
    error.value = e instanceof Error ? e.message : '无法发起飞书登录'
    feishuLoading.value = false
  }
}

async function onSubmit() {
  error.value = ''
  loading.value = true
  try {
    await login({
      username: form.username.trim(),
      password: form.password
    }, challenge.value?.headers())
    // 登录成功回原页面（如果有 redirect 参数），否则回首页
    const redirect = typeof route.query.redirect === 'string'
      ? route.query.redirect
      : '/'
    await navigateTo(redirect)
  } catch (e) {
    if ((e as {status?:number}).status===428) needChallenge.value=true
    if (challenge.value) await challenge.value.renew()
    // 后端返回的错误信息（比如「用户名或密码错误」）直接展示
    error.value = e instanceof Error ? e.message : '登录失败'
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>.consoleLogin{display:grid;grid-template-columns:1fr 1fr;align-items:center;gap:40px;max-width:940px;margin:auto;min-height:65vh}.intro img{border-radius:14px}.intro h2{font-size:30px;margin:12px 0}.intro p{margin:12px 0}.consoleLogin .auth-card{width:100%;margin:auto}@media(max-width:760px){.consoleLogin{display:block}.intro{display:none}}</style>
