export default defineEventHandler(async event => {
  await consoleAdmin(event)
  checkConsoleSize(event, 8192)
  const body = await readBody(event)
  function field(key:string, max:number) {
    const value = body?.[key]
    if (typeof value !== 'string' || value.length > max || !value.trim()) throw createError({statusCode:400, message:'请填写有效的站点信息'})
    return value.trim()
  }
  const site = {name:field('name',40), subtitle:field('subtitle',80), description:field('description',240), footer:field('footer',120)}
  saveSiteFile('site.json',site)
  return site
})
