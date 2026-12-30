<template>
  <div class="app">
    <NuxtLayout>
      <NuxtPage />
    </NuxtLayout>
  </div>
</template>

<script setup lang="ts">
useHead({
  titleTemplate: '%s | Nebula Blog'
})

const { restore, refresh } = useAuth()

/**
 * 页面加载时恢复登录态。
 *
 * <p>放 onMounted 而不是 setup 顶层：
 * SSR 阶段没有 localStorage，直接访问会报错，
 * 而且服务端渲染出的 HTML 和客户端不一致（hydration mismatch）。
 *
 * <p>restore 只读本地缓存（快，不发请求），
 * refresh 才发 /me 确认 token 没过期。
 * 两个分开是为了首屏不用等网络请求。
 */
onMounted(async () => {
  if (!import.meta.dev && window.isSecureContext && 'serviceWorker' in navigator) {
    navigator.serviceWorker.register('/sw.js').catch(() => console.warn('离线提示页暂不可用'))
  }
  restore()
  if (import.meta.client) {
    await refresh()
  }
})
</script>
