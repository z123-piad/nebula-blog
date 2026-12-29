<template>
  <div class="page auth-page">
    <div class="card auth-card">
      <h1>登录</h1>
      <p class="muted">登录后可以写文章、管理内容</p>

      <!-- 错误提示 -->
      <div v-if="error" class="alert error">{{ error }}</div>
      <!-- 成功提示（从注册页跳过来时） -->
      <div v-if="notice" class="alert success">{{ notice }}</div>

      <form class="form" @submit.prevent="onSubmit">
        <div class="field">
          <label class="label" for="username">用户名</label>
          <input
            id="username"
            v-model="form.username"
            class="input"
            type="text"
            autocomplete="username"
            required
            placeholder="你的登录名"
          >
        </div>

        <div class="field">
          <label class="label" for="password">密码</label>
          <input
            id="password"
            v-model="form.password"
            class="input"
            type="password"
            autocomplete="current-password"
            required
            placeholder="密码"
          >
        </div>

        <div class="actions">
          <button class="btn btn-primary" type="submit" :disabled="loading">
            {{ loading ? '登录中…' : '登录' }}
          </button>
          <NuxtLink to="/register" class="link">还没有账号？去注册</NuxtLink>
        </div>
      </form>
    </div>
  </div>
</template>

<script setup lang="ts">
useHead({ title: '登录' })

const { login, isLoggedIn } = useAuth()
const route = useRoute()

const form = reactive({
  username: '',
  password: ''
})

const loading = ref(false)
const error = ref('')
const notice = ref('')

// 已经登录了就不用看这个页
if (import.meta.client && isLoggedIn.value) {
  await navigateTo('/')
}

// 从注册页跳过来时带的提示
if (route.query.registered === '1') {
  notice.value = '注册成功，请登录'
}

async function onSubmit() {
  error.value = ''
  loading.value = true
  try {
    await login({
      username: form.username.trim(),
      password: form.password
    })
    // 登录成功回原页面（如果有 redirect 参数），否则回首页
    const redirect = typeof route.query.redirect === 'string'
      ? route.query.redirect
      : '/'
    await navigateTo(redirect)
  } catch (e) {
    // 后端返回的错误信息（比如「用户名或密码错误」）直接展示
    error.value = e instanceof Error ? e.message : '登录失败'
  } finally {
    loading.value = false
  }
}
</script>
