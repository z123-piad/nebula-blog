<template>
  <div class="layout" :data-theme="theme">
    <header class="header">
      <div class="container">
        <NuxtLink to="/" class="logo">🌌 Nebula Blog</NuxtLink>

        <nav class="nav">
          <NuxtLink to="/">首页</NuxtLink>
          <NuxtLink to="/archive">归档</NuxtLink>
          <NuxtLink to="/categories">分类</NuxtLink>
          <NuxtLink to="/links">友链</NuxtLink>
          <NuxtLink to="/about">关于</NuxtLink>

          <!-- 管理员才看到的入口 -->
          <NuxtLink v-if="isAdmin" to="/admin" class="btn nav-auth">🛠️ 管理后台</NuxtLink>

          <button
            class="theme-toggle"
            :title="theme === 'dark' ? '切换到亮色' : '切换到暗色'"
            @click="toggle"
          >
            {{ theme === 'dark' ? '☀️' : '🌙' }}
          </button>

          <!-- 未登录：登录 / 注册 -->
          <template v-if="!isLoggedIn">
            <NuxtLink to="/login" class="btn nav-auth">登录</NuxtLink>
            <NuxtLink to="/register" class="nav-write">注册</NuxtLink>
          </template>

          <!-- 已登录：显示用户名 + 退出 -->
          <template v-else>
            <NuxtLink to="/write" class="nav-write">✍️ 写文章</NuxtLink>
            <NuxtLink to="/me" class="nav-user" :title="'个人中心'">
              {{ user?.displayName || user?.username }}
            </NuxtLink>
            <button class="btn btn-sm btn-ghost" @click="onLogout">退出</button>
          </template>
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
const { isLoggedIn, isAdmin, user, logout } = useAuth()

async function onLogout() {
  await logout()
}
</script>
