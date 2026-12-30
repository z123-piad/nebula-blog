import { randomUUID } from 'node:crypto'
import { mkdirSync, writeFileSync } from 'node:fs'
import { join } from 'node:path'
export default defineEventHandler(async event => {
  await consoleAdmin(event)
  checkConsoleSize(event, 5*1024*1024 + 8192)
  const file = (await readMultipartFormData(event))?.[0]
  if (!file?.filename || file.data.length > 5*1024*1024) throw createError({statusCode:400,message:'请选择不超过 5 MB 的图片'})
  const head = file.data.subarray(0,12).toString('hex')
  const ext = head.startsWith('89504e470d0a1a0a') ? 'png' : head.startsWith('ffd8ff') ? 'jpg' : /^52494646.{8}57454250/.test(head) ? 'webp' : ''
  if (!ext) throw createError({statusCode:415,message:'仅支持 PNG、JPEG、WebP 图片'})
  const rows = loadSiteFile('media.json', [] as {id:string,name:string,size:number,time:number}[])
  if (rows.reduce((n,f)=>n+f.size,0)+file.data.length > 2*1024**3) throw createError({statusCode:413,message:'媒体库已满'})
  const row = {id:randomUUID()+'.'+ext,name:file.filename.slice(0,150),size:file.data.length,time:Date.now()}
  mkdirSync(join(consoleDir,'media'), {recursive:true,mode:0o700})
  writeFileSync(join(consoleDir,'media',row.id),file.data,{flag:'wx',mode:0o600})
  saveSiteFile('media.json',[row,...rows])
  return row
})
