import { readFile } from 'node:fs/promises'
import { join } from 'node:path'
export default defineEventHandler(async event => {
  const id = getRouterParam(event,'id') || ''
  if (!/^[0-9a-f-]{36}\.(png|jpg|webp)$/.test(id)) throw createError({statusCode:404})
  const data = await readFile(join(consoleDir,'media',id)).catch(()=>null)
  if (!data) throw createError({statusCode:404})
  setResponseHeaders(event,{'Content-Type':'image/'+id.split('.')[1]!.replace('jpg','jpeg'),'X-Content-Type-Options':'nosniff','Content-Security-Policy':"default-src 'none'; sandbox"})
  return data
})
