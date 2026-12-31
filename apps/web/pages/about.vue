<template>
  <div class="page">
    <div class="about-wrap">
      <!-- 居中 Hero -->
      <section class="about-hero">
        <div class="about-avatar">🌌</div>
        <h1>Nebula Blog</h1>
        <p class="about-motto">「用最新的技术，写自己的字」</p>
      </section>

      <!-- 关于我 -->
      <section class="about-card">
        <h2>🧭 关于我</h2>
        <p>
          一个用最新技术栈<strong>从零搭建</strong>的个人博客。
          它的目的不是「有一个博客」，而是<strong>练习最新的技术架构</strong>。
        </p>
        <p>
          所以这里没有 WordPress，没有 Hexo，没有现成的博客系统 ——
          后端、前端、桌面端、移动端都是自己写的。
        </p>
        <p>
          文章大多写于深夜：不追热点，只写真正消化过的东西。
          遇到坑就记下来，免得别人（和未来的自己）再踩一遍。
        </p>
      </section>

      <!-- 技术栈 -->
      <section class="about-card">
        <h2>🛠️ 我在用的技术</h2>
        <div class="skill-row">
          <span class="tag tag-blue">Java 25</span>
          <span class="tag tag-green">Spring Boot 3.5</span>
          <span class="tag tag-blue">Nuxt 4</span>
          <span class="tag tag-purple">Vue 3</span>
          <span class="tag tag-teal">TypeScript</span>
          <span class="tag tag-orange">PostgreSQL</span>
          <span class="tag tag-red">Elasticsearch</span>
          <span class="tag tag-gray">Redis</span>
          <span class="tag tag-green">Docker</span>
          <span class="tag tag-purple">Tauri 2（规划中）</span>
          <span class="tag tag-teal">PWA</span>
        </div>
        <table class="data-table" style="margin-top: 16px">
          <thead>
            <tr><th>层</th><th>选型</th><th>版本</th></tr>
          </thead>
          <tbody>
            <tr><td>后端</td><td>Spring Boot</td><td>3.5.3</td></tr>
            <tr><td>语言</td><td>Java（LTS）</td><td>25</td></tr>
            <tr><td>Web 前端</td><td>Nuxt + Vue</td><td>4.7.1 / 3.5.48</td></tr>
            <tr><td>桌面端</td><td>Tauri</td><td>2（规划中）</td></tr>
            <tr><td>移动端</td><td>PWA / Capacitor</td><td>规划中</td></tr>
            <tr><td>数据库</td><td>PostgreSQL（本地 H2）</td><td>17 / 8.x</td></tr>
          </tbody>
        </table>
      </section>

      <!-- 时间线 -->
      <section class="about-card">
        <h2>🌱 数字花园的时间线</h2>
        <div>
          <div class="tl-item">
            <span class="tl-dot"></span>
            <span class="tl-year">2026</span>
            <div class="tl-content">
              <b>Nebula Blog 上线</b>
              <span>Spring Boot 3.5 + Java 25 + Nuxt 4，混合检索与飞书登录落地</span>
            </div>
          </div>
          <div class="tl-item">
            <span class="tl-dot"></span>
            <span class="tl-year">2026</span>
            <div class="tl-content">
              <b>外网穿透 + HTTPS 域名</b>
              <span>frp 隧道 + Nginx 终止 TLS，www.houttuynia.cn 可公开访问</span>
            </div>
          </div>
          <div class="tl-item">
            <span class="tl-dot"></span>
            <span class="tl-year">2025</span>
            <div class="tl-content">
              <b>设计系统与管理台重写</b>
              <span>Notion 风格暖白组件库，前台与管理端共享一套样式</span>
            </div>
          </div>
          <div class="tl-item">
            <span class="tl-dot"></span>
            <span class="tl-year">2025</span>
            <div class="tl-content">
              <b>第一行代码</b>
              <span>从「想练最新技术」开始，博客只是载体</span>
            </div>
          </div>
        </div>
      </section>

      <!-- 联系我 -->
      <section class="about-card">
        <h2>📮 找到我</h2>
        <p>欢迎交流、约稿或者仅仅是打个招呼：</p>
        <div class="contact-grid">
          <a class="contact-item" href="mailto:admin@nebula.blog">
            <span class="ci-ico">📮</span>admin@nebula.blog
          </a>
          <a class="contact-item" href="https://github.com/z123-piad" target="_blank" rel="noopener">
            <span class="ci-ico">🐙</span>@z123-piad
          </a>
          <button class="contact-item" type="button" @click="copyRss">
            <span class="ci-ico">📡</span>{{ rssCopied ? '已复制' : 'RSS 订阅' }}
          </button>
        </div>
      </section>

      <!-- 安装到手机或桌面 -->
      <section class="about-card">
        <h2>📱 安装到手机或桌面</h2>
        <p>
          请通过 HTTPS 打开本站。安卓 Chrome 可在菜单中选择「安装应用」，
          iPhone 或 iPad 可在 Safari 的分享菜单中选择「添加到主屏幕」。
          电脑上的 Chrome 和 Edge 可使用地址栏的安装按钮。
        </p>
        <p class="muted">阅读和写作需要联网。断网时重新打开应用，会显示重试入口。</p>
      </section>

      <!-- 设计原则 + 当前状态 -->
      <section class="about-card">
        <h2>🧭 设计原则</h2>
        <ul class="principles">
          <li><strong>模块化单体</strong> —— 物理上一个进程，逻辑上多个模块，为将来拆分留好边界</li>
          <li><strong>契约优先</strong> —— 前后端通过明确的类型定义交互，不靠猜</li>
          <li><strong>不为新牺牲可用</strong> —— 技术栈要新，但不能因为追新把项目搞挂</li>
          <li><strong>可观测性优先</strong> —— 出了问题能查，比什么都重要</li>
        </ul>
      </section>

      <section class="about-card">
        <h2>✅ 当前状态</h2>
        <ul class="checklist">
          <li class="done">后端骨架（Spring Boot 3.5.3 + Java 25）</li>
          <li class="done">前端骨架（Nuxt 4 + Vue 3）</li>
          <li class="done">文章 CRUD + 标签 + 分类 + 归档</li>
          <li class="done">用户系统（密码 + 飞书登录）与权限</li>
          <li class="done">两级评论 + 管理端审核</li>
          <li class="done">混合检索（ES 全文 + 向量语义）</li>
          <li class="done">看板 / 文章管理 / 评论管理 / 个人中心</li>
          <li class="done">手机与桌面浏览器可安装 PWA，支持离线提示</li>
        </ul>
      </section>

      <!-- 支持我 -->
      <section class="about-card">
        <h2>☕ 支持我</h2>
        <p>如果文章对你有帮助，可以请我喝杯咖啡 —— 这将直接转化为下一篇文章的深夜燃料。</p>
        <div class="skill-row" style="margin-top: 14px">
          <button class="btn btn-primary" type="button" @click="supportMsg">请喝咖啡</button>
          <button class="btn btn-outline" type="button" @click="copyRss">📡 RSS 订阅</button>
        </div>
        <p v-if="tipMsg" class="muted small" style="margin-top: 10px">{{ tipMsg }}</p>
      </section>
    </div>
  </div>
</template>

<script setup lang="ts">
useHead({ title: '关于' })

const rssCopied = ref(false)
const tipMsg = ref('')

async function copyRss() {
  const url = typeof location !== 'undefined' ? `${location.origin}/rss.xml` : '/rss.xml'
  try {
    await navigator.clipboard.writeText(url)
    rssCopied.value = true
    tipMsg.value = `RSS 地址已复制：${url}`
    setTimeout(() => (rssCopied.value = false), 2000)
  } catch {
    tipMsg.value = `RSS 地址：${url}`
  }
}

function supportMsg() {
  tipMsg.value = '感谢支持！收款码还没接上，先记在小本本上了 ☕'
}
</script>
