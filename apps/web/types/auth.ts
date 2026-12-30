/**
 * 认证相关的类型定义。
 *
 * @author nebula
 */

/** 登录后的用户信息（对应后端 UserResponse） */
export interface AuthUser {
  id: number
  username: string
  displayName: string
  email: string | null
  role: 'USER' | 'ADMIN' | 'EDITOR' | 'MODERATOR'
  enabled: boolean
  createdAt: string
}

/** 认证接口的统一响应（对应后端 AuthResponse） */
export interface AuthResponse {
  token: string
  user: AuthUser
}

/** 注册请求 */
export interface RegisterPayload {
  username: string
  password: string
  displayName?: string
  email?: string
}

/** 登录请求 */
export interface LoginPayload {
  username: string
  password: string
}
