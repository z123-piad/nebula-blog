import type { H3Event } from 'h3'
import { homedir } from 'node:os'
import { join } from 'node:path'
import { mkdirSync, readFileSync, renameSync, writeFileSync } from 'node:fs'

export const consoleDir = process.env.NEBULA_SITE_DIR || join(homedir(), '.local/share/nebula-blog')
export function loadSiteFile<T>(file: string, fallback: T): T {
  try { return JSON.parse(readFileSync(join(consoleDir, file), 'utf8')) as T }
  catch (error: any) { if (error.code === 'ENOENT') return fallback; throw error }
}
export function saveSiteFile(file: string, value: unknown) {
  mkdirSync(consoleDir, { recursive: true, mode: 0o700 })
  const path = join(consoleDir, file)
  writeFileSync(path + '.tmp', JSON.stringify(value), { mode: 0o600 })
  renameSync(path + '.tmp', path)
}
export async function consoleAdmin(event: H3Event, media=false) {
  setResponseHeader(event, 'Cache-Control', 'private, no-store')
  const authorization = getHeader(event, 'authorization')
  if (!authorization?.startsWith('Bearer ')) throw createError({statusCode:401})
  const base = process.env.NUXT_API_PROXY_TARGET || 'http://127.0.0.1:8088'
  const result = await $fetch<{user:{role:string,enabled:boolean}}>(base + '/api/auth/me', {
    headers: { authorization }, timeout: 5000, retry: 0, redirect: 'error'
  }).catch(() => null)
  if (!result?.user.enabled || (result.user.role !== 'ADMIN' && !(media && result.user.role==='EDITOR'))) throw createError({statusCode:403, message:'需要管理员权限'})
}
export type Traffic = {total:number, days:Record<string,Record<string,number>>}
export const readTraffic = () => loadSiteFile<Traffic>('traffic.json', {total:0,days:{}})
export function checkConsoleSize(event:H3Event, limit:number){
  const length=Number(getHeader(event,'content-length'))
  if (!Number.isSafeInteger(length) || length<1 || length>limit || getHeader(event,'transfer-encoding')) throw createError({statusCode:413,message:'请求体大小无效'})
}
