import { get, mutate, postWithCsrf } from './client'
import type { SystemRole } from './types'

export interface LoginRequest { email: string; password: string }
export interface RegisterRequest extends LoginRequest { fullName: string }
export interface RegisteredUser { id: string; fullName: string; email: string; role: SystemRole }

export const register = (data: RegisterRequest) =>
  postWithCsrf<RegisteredUser>('/api/auth/register', data)
export const login = (data: LoginRequest) =>
  postWithCsrf<void>('/api/auth/login', data)

export const getCurrentUser = () => get<RegisteredUser>('/api/auth/me')
export const logout = () => mutate('/api/auth/logout', 'POST')
export const changePassword = (oldPassword: string, newPassword: string) =>
  mutate('/api/auth/change-password', 'POST', { oldPassword, newPassword })
