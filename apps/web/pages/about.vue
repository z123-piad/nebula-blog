<template>
  <div class="page about-page">
    <!-- 居中 Hero -->
    <section class="about-hero">
      <div class="about-avatar">🌌</div>
      <h1>Nebula Blog</h1>
      <p class="about-motto">「用最新的技术，写自己的字」</p>
    </section>

    <section class="card">
      <h2>安装到手机或桌面</h2>
      <p>请通过 HTTPS 打开本站。安卓 Chrome 可在菜单中选择「安装应用」，iPhone 或 iPad 可在 Safari 的分享菜单中选择「添加到主屏幕」。电脑上的 Chrome 和 Edge 可使用地址栏的安装按钮。</p>
      <p class="muted">阅读和写作需要联网。断网时重新打开应用，会显示重试入口。</p>
    </section>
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
      <table class="data-table">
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
        <li class="done">✅ 文章 CRUD + 标签 + 分类 + 归档</li>
        <li class="done">✅ 用户系统（密码 + 飞书登录）与权限</li>
        <li class="done">✅ 两级评论 + 管理端审核</li>
        <li class="done">✅ 混合检索（ES 全文 + 向量语义）</li>
        <li class="done">✅ 看板 / 文章管理 / 评论管理 / 个人中心</li>
        <li class="done">手机与桌面浏览器可安装 PWA，支持离线提示</li>
      </ul>
    </section>
  </div>
</template>

<script setup lang="ts">
useHead({ title: '关于' })
</script>

<style scoped>
.about-hero {
  display: flex;
  flex-direction: column;
  align-items: center;
  text-align: center;
  padding: 28px 0 18px;
}

.about-avatar {
  font-size: 48px;
  line-height: 1;
  margin-bottom: 12px;
}

.about-hero h1 {
  font-size: 26px;
  margin: 0 0 6px;
}

.about-motto {
  color: var(--color-muted);
  font-size: 14px;
  margin: 0;
}
</style>
