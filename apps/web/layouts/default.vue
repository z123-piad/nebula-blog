<template>
  <div class="layout" :data-theme="theme">
    <header class="header">
      <div class="container">
        <NuxtLink to="/" class="logo">🌌 Nebula Blog</NuxtLink>

        <nav class="nav">
          <NuxtLink to="/">首页</NuxtLink>
          <NuxtLink to="/about">关于</NuxtLink>
          <button
            class="theme-toggle"
            :title="theme === 'dark' ? '切换到亮色' : '切换到暗色'"
            @click="toggle"
          >
            {{ theme === 'dark' ? '☀️' : '🌙' }}
          </button>
          <NuxtLink to="/write" class="nav-write">✍️ 写文章</NuxtLink>
        </nav>
      </div>
    </header>

    <main class="main">
      <div class="container">
        <slot />
      </div>
    </main>

    <footer class="footer">
      <div class="container">
        <p>© {{ year }} Nebula Blog · 用最新技术栈从零搭建</p>
        <p class="muted small">
          Spring Boot 3.5.3 + Java 25 · Nuxt 4 + Vue 3
        </p>
      </div>
    </footer>
  </div>
</template>

<script setup lang="ts">
const year = new Date().getFullYear()
const { theme, toggle } = useTheme()
</script>
