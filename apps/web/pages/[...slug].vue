<template>
  <div class="page">
    <div class="nf-wrap">
      <div class="nf-ico">🛸</div>
      <div class="nf-code">404</div>
      <h1 class="nf-title">这一页飞去了另一个星系</h1>
      <p class="nf-desc">
        你访问的页面不存在，或者已经被移动 / 删除了。<br />
        别担心，花园里还有很多值得一看的文章。
      </p>

      <div class="nf-actions">
        <NuxtLink to="/" class="btn btn-primary btn-lg">🏠 回到首页</NuxtLink>
        <NuxtLink to="/?search=1" class="btn btn-outline btn-lg">🔍 搜索文章</NuxtLink>
        <NuxtLink to="/archive" class="btn btn-outline btn-lg">🗂️ 浏览归档</NuxtLink>
      </div>

      <p class="nf-tip">
        如果你是通过站内链接到达这里的，请告诉我：
        <a class="link" href="mailto:admin@nebula.blog">admin@nebula.blog</a>
      </p>
    </div>

    <div class="nf-reco">
      <div class="section-head"><h2>✨ 也许你在找这些</h2></div>
      <div class="grid-3">
        <NuxtLink v-for="item in recommendations" :key="item.to" :to="item.to" class="feat-mini">
          <span class="tag" :class="item.tagClass">{{ item.tag }}</span>
          <h4>{{ item.title }}</h4>
          <p>{{ item.desc }}</p>
        </NuxtLink>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
useHead({ title: '404' })

const recommendations = [
  {
    to: '/',
    tag: '首页',
    tagClass: 'tag-blue',
    title: '最新文章',
    desc: '博客首页，最新发布的文章都在这里。',
  },
  {
    to: '/archive',
    tag: '归档',
    tagClass: 'tag-teal',
    title: '按时间浏览',
    desc: '所有文章按年月归档，适合随便逛逛。',
  },
  {
    to: '/categories',
    tag: '分类',
    tagClass: 'tag-purple',
    title: '分类专栏',
    desc: '技术、架构、生活随笔，按主题阅读。',
  },
]
</script>
