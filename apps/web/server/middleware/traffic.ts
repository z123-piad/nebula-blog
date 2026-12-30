// Count completed HTML document loads only. Store no URLs, IPs, cookies or user IDs.
export default defineEventHandler(event => {
  if (event.method !== 'GET' || !getHeader(event, 'accept')?.includes('text/html')) return
  const url = getRequestURL(event)
  if (!/^\/(?:$|(?:article|category)\/[^/]+\/?$|(?:about|archive|links|categories)\/?$)/.test(url.pathname)) return
  const date = new Date(Date.now()+8*3600000).toISOString().slice(0,10)
  let source = '直接访问'
  try {
    const ref = new URL(getHeader(event, 'referer') || '').hostname
    source = ref === url.hostname ? '站内' : /(^|\.)(baidu|bing|google|sogou)\./.test(ref) ? '搜索' : /(^|\.)(weibo|zhihu|t|qq|twitter|x)\./.test(ref) ? '社交' : '其他外链'
  } catch { /* No valid referrer */ }
  event.node.res.once('finish', () => {
    if (event.node.res.statusCode !== 200) return
    try {
      const stats = readTraffic()
      const day = stats.days[date] ||= {}
      day[source] = (day[source] || 0) + 1
      stats.total++
      for (const old of Object.keys(stats.days).sort().slice(0,-90)) delete stats.days[old]
      saveSiteFile('traffic.json', stats)
    } catch { console.warn('无法写入站点访问统计') }
  })
})
