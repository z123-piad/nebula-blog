// https://nuxt.com/docs/api/configuration/nuxt-config
export default defineNuxtConfig({
  compatibilityDate: '2025-07-15',
  devtools: { enabled: true },

  modules: [],

  // dev server 的 Host 白名单 —— 经 frp 隧道从公网访问时，
  // Host 头是域名（www.houttuynia.cn），不加进去会被 Vite 拦成 403。
  // allowedHosts: true 表示不限制（dev server 只监听本机/局域网，
  // 公网流量都经过 nginx 反代进来，风险可控）。
  vite: {
    server: {
      allowedHosts: true
    }
  },

  css: ['~/assets/css/main.css'],

  app: {
    head: {
      title: 'Nebula Blog',
      htmlAttrs: { lang: 'zh-CN' },
      meta: [
        { charset: 'utf-8' },
        { name: 'viewport', content: 'width=device-width, initial-scale=1' },
        { name: 'description', content: 'Nebula Blog - 个人博客' }
      ]
    }
  },

  runtimeConfig: {
    public: {
      // 同源相对路径：前端 dev server 已把 /api/** 代理到后端（见下方 nitro 配置）。
      // 用相对路径后，局域网其他设备访问 192.168.1.126:3000 也能正常调接口，
      // 不会去请求访问者自己的 localhost。需要跨域直连后端时用环境变量覆盖。
      apiBase: process.env.NUXT_PUBLIC_API_BASE || ''
    }
  },

  nitro: {
    routeRules: {
      // 文章详情：SSR + 缓存 60s —— 首字节快很多，
      // 代价是新发的文章最迟 1 分钟才反映到 HTML
      // （搜索引擎和读者都感知不到这个延迟）
      '/article/**': {
        prerender: false,
        swr: 60
      },
      // RSS / sitemap 由后端生成，前端只做转发。
      // dev 环境走 Vite proxy，生产走下面的 nitro handler。
      '/feed.xml': {
        cors: true,
        headers: { 'cache-control': 'public, max-age=300' },
        proxy: `${process.env.NUXT_API_PROXY_TARGET || 'http://localhost:8088'}/feed.xml`
      },
      '/sitemap.xml': {
        cors: true,
        headers: { 'cache-control': 'public, max-age=300' },
        proxy: `${process.env.NUXT_API_PROXY_TARGET || 'http://localhost:8088'}/sitemap.xml`
      },
      '/api/**': {
        proxy: `${process.env.NUXT_API_PROXY_TARGET || 'http://localhost:8088'}/api/**`
      }
    }
  }
})
