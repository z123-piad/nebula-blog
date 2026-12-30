/**
 * sitemap.xml 的后端转发。
 *
 * <p>和 {@code feed.xml.get.ts} 是同一套逻辑的两个入口 ——
 * Nitro 的文件路由按文件名匹配，一个文件只能处理一个路径，
 * 所以拆成两个（共用的 passthrough 逻辑在各自文件里重复一次，
 * 比抽一个 _lib 文件更直白：这个转发一共就 40 行）。
 *
 * <p>目标读者是搜索引擎爬虫，所以 Content-Type 必须是
 * {@code application/xml}，缓存 5 分钟。
 *
 * @author nebula
 */

function apiBase(): string {
  return process.env.NUXT_API_PROXY_TARGET || 'http://localhost:8088'
}

export default defineEventHandler(async (event) => {
  try {
    const res = await fetch(`${apiBase()}/sitemap.xml`)

    if (!res.ok) {
      setResponseStatus(event, res.status)
      setHeader(event, 'content-type', 'application/json;charset=UTF-8')
      return JSON.stringify({
        status: res.status,
        error: 'Bad Gateway',
        message: `后端 /sitemap.xml 返回 ${res.status}`
      })
    }

    const body = await res.text()
    setHeader(event, 'content-type', 'application/xml;charset=UTF-8')
    setHeader(event, 'cache-control', 'public, max-age=300')
    return body
  } catch {
    setResponseStatus(event, 502)
    setHeader(event, 'content-type', 'application/json;charset=UTF-8')
    return JSON.stringify({
      status: 502,
      error: 'Bad Gateway',
      message: '无法连接后端服务'
    })
  }
})
