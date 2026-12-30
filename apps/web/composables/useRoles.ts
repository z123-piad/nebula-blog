import type { AuthUser } from '~/types/auth'
export const roleNames={ADMIN:'管理员',EDITOR:'编辑',MODERATOR:'评论审核员',USER:'普通用户'}
export function consoleHome(role?:AuthUser['role']){
  if(role==='EDITOR')return '/admin/articles'
  if(role==='MODERATOR')return '/admin/comments'
  return role==='ADMIN'?'/admin':'/admin-access'
}
export function canVisit(role:AuthUser['role']|undefined,path:string){
  if(role==='ADMIN')return true
  if(role==='EDITOR')return ['/admin/articles','/admin/editor','/admin/media'].includes(path)
  return role==='MODERATOR' && path==='/admin/comments'
}
