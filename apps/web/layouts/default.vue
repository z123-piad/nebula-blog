<template>
  <div class="layout">
    <header class="header">
      <div class="container">
        <NuxtLink to="/" class="logo">🌌 Nebula Blog</NuxtLink>
        <nav class="nav">
          <NuxtLink to="/">首页</NuxtLink>
          <NuxtLink to="/about">关于</NuxtLink>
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
        <p>© {{ new Date().getFullYear() }} Nebula Blog · 用最新技术栈搭建</p>
      </div>
    </footer>
  </div>
</template>

<script setup lang="ts">
</script>
