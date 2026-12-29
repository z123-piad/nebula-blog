<template>
  <div class="page center">
    <div class="code-404">404</div>
    <h1>页面不存在</h1>
    <p class="lead">你访问的地址没有对应的页面。</p>
    <NuxtLink to="/" class="btn btn-primary">← 回到首页</NuxtLink>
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
  font-size: 6rem;
  font-weight: 800;
  color: var(--color-border);
  line-height: 1;
  margin-bottom: 12px;
}
</style>
