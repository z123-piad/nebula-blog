<template>
  <div class="page auth-page">
    <div class="card auth-card">
      <h1>注册</h1>
      <p class="muted">创建一个账号，开始写文章</p>

      <div v-if="error" class="notice error">{{ error }}</div>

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
            minlength="3"
            maxlength="50"
            placeholder="3-50 个字符，登录时用"
          >
          <span class="form-hint">登录名，注册后不可更改</span>
        </div>

        <div class="field">
          <label class="form-label" for="displayName">显示名</label>
          <input
            id="displayName"
            v-model="form.displayName"
            class="form-input"
            type="text"
            autocomplete="nickname"
            maxlength="100"
            placeholder="留空则使用用户名"
          >
          <span class="form-hint">文章作者、评论里显示的名字</span>
        </div>

        <div class="field">
          <label class="form-label" for="password">密码</label>
          <input
            id="password"
            v-model="form.password"
            class="form-input"
            type="password"
            autocomplete="new-password"
            required
            minlength="6"
            maxlength="100"
            placeholder="至少 6 位"
          >
        </div>

        <div class="field">
          <label class="form-label" for="password2">确认密码</label>
          <input
            id="password2"
            v-model="form.password2"
            class="form-input"
            type="password"
            autocomplete="new-password"
            required
            placeholder="再输一遍密码"
          >
        </div>

        <AccountChallenge v-if="needChallenge" ref="challenge" />
        <div class="actions">
          <button class="btn btn-primary" type="submit" :disabled="loading">
            {{ loading ? '注册中…' : '注册' }}
          </button>
          <NuxtLink to="/login" class="link">已有账号？去登录</NuxtLink>
        </div>
      </form>
    </div>
  </div>
</template>

<script setup lang="ts">
useHead({ title: '注册' })

const { register, isLoggedIn } = useAuth()

const form = reactive({
  username: '',
  displayName: '',
  password: '',
  password2: ''
})

const challenge=ref<{headers:()=>Record<string,string>,renew:()=>Promise<void>}>()
const needChallenge=ref(true)
const loading = ref(false)
const error = ref('')

if (import.meta.client && isLoggedIn.value) {
  await navigateTo('/')
}

async function onSubmit() {
  error.value = ''

  // 前端先做一遍校验，比等后端 400 快，也省一次网络请求
  if (form.password !== form.password2) {
    error.value = '两次输入的密码不一致'
    return
  }
  if (form.password.length < 6) {
    error.value = '密码至少 6 位'
    return
  }
  if (form.username.trim().length < 3) {
    error.value = '用户名至少 3 个字符'
    return
  }

  loading.value = true
  try {
    await register({
      username: form.username.trim(),
      password: form.password,
      displayName: form.displayName.trim() || undefined
    }, challenge.value?.headers())
    // 注册接口直接返回 token，已经登录态了，回首页
    await navigateTo('/')
  } catch (e) {
    if ((e as {status?:number}).status===428) needChallenge.value=true
    if (challenge.value) await challenge.value.renew()
    error.value = e instanceof Error ? e.message : '注册失败'
  } finally {
    loading.value = false
  }
}
</script>
