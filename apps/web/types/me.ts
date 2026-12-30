/**
 * 「我的」相关的类型定义。
 *
 * 和后端 com.nebula.blog.user.{ProfileResponse, ProfileUpdateRequest,
 * ChangePasswordRequest} 保持一致 —— 这是前后端的契约。
 */

/** 个人资料（含 bio / avatarUrl，比登录返回的 AuthUser 多两项） */
export interface ProfileResponse {
  id: number
  username: string
  displayName: string | null
  email: string | null
  bio: string | null
  avatarUrl: string | null
  role: 'USER' | 'ADMIN'
  enabled: boolean
  createdAt: string
}

/**
 * 修改个人资料的载荷。
 *
 * <p>null 表示「不改这一项」，空字符串表示「清空」——
 * 和后端语义一致，前端要区分「没动输入框」和「清空了」。
 */
export interface ProfileUpdatePayload {
  displayName?: string | null
  email?: string | null
  bio?: string | null
}

/** 修改密码的载荷 */
export interface ChangePasswordPayload {
  oldPassword: string
  newPassword: string
}
