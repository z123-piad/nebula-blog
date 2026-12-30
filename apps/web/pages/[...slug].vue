<template>
  <div class="page center">
    <div class="code-404">🛸</div>
    <h1>这一页飞去了另一个星系</h1>
    <p class="lead">你访问的地址没有对应的页面，可能已被移动或删除。</p>

    <div class="fallback-actions">
      <NuxtLink to="/" class="btn btn-primary">回到首页</NuxtLink>
      <NuxtLink to="/" class="btn">搜索文章</NuxtLink>
      <NuxtLink to="/archive" class="btn">浏览归档</NuxtLink>
    </div>

    <p class="muted small">
      如果确认是站内链接失效，欢迎<a href="mailto:admin@nebula.blog">发邮件反馈</a>
    </p>
  </div>
</template>

<script setup lang="ts">
useHead({ title: '404' })
</script>

<style scoped>
.center {
  text-align: center;
  padding-top: 60px;
}

.code-404 {
  font-size: 5rem;
  line-height: 1;
  margin-bottom: 12px;
}

.fallback-actions {
  display: flex;
  justify-content: center;
  gap: 10px;
  flex-wrap: wrap;
  margin: 18px 0;
}
</style>
