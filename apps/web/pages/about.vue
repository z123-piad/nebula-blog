<template>
  <div class="page">
    <h1>关于</h1>

    <section class="card">
      <h2>这个博客是什么</h2>
      <p>
        一个用最新技术栈<strong>从零搭建</strong>的个人博客。
        它的目的不是「有一个博客」，而是<strong>练习最新的技术架构</strong>。
      </p>
      <p>
        所以这里没有 WordPress，没有 Hexo，没有现成的博客系统 ——
        后端、前端、桌面端、移动端都是自己写的。
      </p>
    </section>

    <section class="card">
      <h2>技术栈</h2>
      <table class="table">
        <thead>
          <tr><th>层</th><th>选型</th><th>版本</th></tr>
        </thead>
        <tbody>
          <tr><td>后端</td><td>Spring Boot</td><td>3.5.3</td></tr>
          <tr><td>语言</td><td>Java（LTS）</td><td>25</td></tr>
          <tr><td>Web 前端</td><td>Nuxt + Vue</td><td>4.7.1 / 3.5.48</td></tr>
          <tr><td>桌面端</td><td>Tauri</td><td>2（规划中）</td></tr>
          <tr><td>移动端</td><td>PWA / Capacitor</td><td>规划中</td></tr>
          <tr><td>数据库</td><td>MySQL（本地 H2）</td><td>8.x</td></tr>
        </tbody>
      </table>
    </section>

    <section class="card">
      <h2>设计原则</h2>
      <ul class="principles">
        <li><strong>模块化单体</strong> —— 物理上一个进程，逻辑上多个模块，为将来拆分留好边界</li>
        <li><strong>契约优先</strong> —— 前后端通过明确的类型定义交互，不靠猜</li>
        <li><strong>不为新牺牲可用</strong> —— 技术栈要新，但不能因为追新把项目搞挂</li>
        <li><strong>可观测性优先</strong> —— 出了问题能查，比什么都重要</li>
      </ul>
    </section>

    <section class="card">
      <h2>当前状态</h2>
      <ul class="checklist">
        <li class="done">✅ 后端骨架（Spring Boot 3.5.3 + Java 25）</li>
        <li class="done">✅ 前端骨架（Nuxt 4 + Vue 3）</li>
        <li class="done">✅ 前后端联调</li>
        <li class="done">✅ 文章 CRUD + 搜索 + 标签</li>
        <li class="todo">⬜ 用户系统与权限</li>
        <li class="todo">⬜ 评论</li>
        <li class="todo">⬜ 全文搜索</li>
        <li class="todo">⬜ 多端适配</li>
      </ul>
    </section>
  </div>
</template>

<script setup lang="ts">
useHead({ title: '关于' })
</script>
