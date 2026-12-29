<template>
  <div class="page">
    <h1>欢迎来到 Nebula Blog</h1>
    <p class="lead">一个用最新技术栈从零搭建的个人博客。</p>

    <section class="card">
      <h2>后端状态</h2>
      <div v-if="pending" class="muted">检查中…</div>
      <div v-else-if="error" class="error">后端连接失败：{{ error }}</div>
      <div v-else class="ok">
        ✅ 后端在线 — <code>{{ health }}</code>
      </div>
      <p class="muted small">API 地址：{{ apiBase }}</p>
    </section>

    <section class="card">
      <h2>技术栈</h2>
      <ul class="stack">
        <li><strong>后端</strong> Spring Boot 3.5.3 + Java 25</li>
        <li><strong>Web</strong> Nuxt 4 + Vue 3</li>
        <li><strong>桌面</strong> Tauri 2</li>
        <li><strong>移动</strong> PWA / Capacitor</li>
      </ul>
    </section>
  </div>
</template>

<script setup lang="ts">
const config = useRuntimeConfig()
const apiBase = config.public.apiBase

const { data, pending, error } = await useFetch<{ status: string }>(
  `${apiBase}/actuator/health`,
  { key: 'health' }
)

const health = computed(() => data.value?.status ?? 'unknown')
</script>
