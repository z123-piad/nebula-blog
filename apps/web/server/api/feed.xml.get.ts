/**
 * RSS / sitemap 的后端转发。
 *
 * <h3>为什么需要这一层</h3>
 *
 * <p>数据在后端（{@code GET /feed.xml}、{@code GET /sitemap.xml}），
 * 但读者和爬虫访问的是前端域名
 * {@code https://www.houttuynia.cn/feed.xml}。
 * 前端没有这两个页面，不转发的话 Nuxt 会掉进
 * {@code pages/[...slug].vue}，返回一个 200 状态的 404 HTML 页 ——
 * 阅读器会以为订阅成功了，其实拿到的是网页。
 *
 * <h3>为什么不用 routeRules 的 proxy</h3>
 *
 * <p>Nitro 的 routeRules proxy 在 dev 模式下不生效（只有 Vite proxy 生效），
 * 而我们现在跑的就是 dev。用 server handler 两个环境都工作，
 * 代价是生产环境多一跳本地转发 —— 对 XML 这种小响应可以忽略。
 *
 * <p>另外 handler 里能精确控制 Content-Type 和缓存头，
 * routeRules 只能透传后端的头。
 *
 * @author nebula
 */

/** 后端地址：和 nuxt.config.ts 的 nitro routeRules 用同一个环境变量 */
function apiBase(): string {
  return process.env.NUXT_API_PROXY_TARGET || 'http://localhost:8088'
}

/**
 * 从后端取一份响应，原样搬给客户端。
 *
 * @param event      Nitro 事件对象
 * @param path       后端路径（如 /feed.xml）
 * @param contentType 不带 charset 的 Content-Type
 */
async function passthrough(
  event: any,
  path: string,
  contentType: string
): Promise<string> {
  try {
    const res = await fetch(`${apiBase()}${path}`)

    if (!res.ok) {
      // 后端没起来或返回错误：明确告诉调用方，不要伪装成 200
      setResponseStatus(event, res.status)
      setHeader(event, 'content-type', 'application/json;charset=UTF-8')
      return JSON.stringify({
        status: res.status,
        error: 'Bad Gateway',
        message: `后端 ${path} 返回 ${res.status}`
      })
    }

    const body = await res.text()
    setHeader(event, 'content-type', `${contentType};charset=UTF-8`)
    setHeader(event, 'cache-control', 'public, max-age=300')
    return body
  } catch {
    // 后端连不上：返回 502，让监控 / 阅读器能发现，而不是静默 404
    setResponseStatus(event, 502)
    setHeader(event, 'content-type', 'application/json;charset=UTF-8')
    return JSON.stringify({
      status: 502,
      error: 'Bad Gateway',
      message: '无法连接后端服务'
    })
  }
}

/** GET /feed.xml —— RSS 2.0 订阅源 */
export default defineEventHandler((event) =>
  passthrough(event, '/feed.xml', 'application/rss+xml')
)
