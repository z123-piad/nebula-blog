export default defineEventHandler(async event => {
  const id = getRouterParam(event,'id') || ''
  if (!/^[0-9a-f-]{36}\.(png|jpg|webp)$/.test(id)) throw createError({statusCode:404})
  const data = await fetchImage(id)
  if (!data) throw createError({statusCode:404})
  setResponseHeaders(event,{'Cache-Control':'public, max-age=86400, immutable','Content-Type':'image/'+id.split('.')[1]!.replace('jpg','jpeg'),'X-Content-Type-Options':'nosniff','Content-Security-Policy':"default-src 'none'; sandbox"})
  return data
})
