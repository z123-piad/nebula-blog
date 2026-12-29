<template>
  <div class="layout">
    <header class="header">
      <div class="container">
        <NuxtLink to="/" class="logo">🌌 Nebula Blog</NuxtLink>

        <nav class="nav">
          <NuxtLink to="/">首页</NuxtLink>
          <NuxtLink to="/about">关于</NuxtLink>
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
</script>
