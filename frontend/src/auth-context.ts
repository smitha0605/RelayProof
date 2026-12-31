import { createContext, useContext } from 'react'
import type { AuthUser, Role } from './api'

export interface AuthContextValue {
  user: AuthUser | null
  loading: boolean
  loadError: string | null
  login: (email: string, password: string) => Promise<void>
  logout: () => Promise<void>
  changePassword: (currentPassword: string, newPassword: string) => Promise<void>
  updateCurrentUserRole: (userId: string, role: Role) => void
}

export const AuthContext = createContext<AuthContextValue | null>(null)

export function useAuth(): AuthContextValue {
  const context = useContext(AuthContext)
  if (!context) throw new Error('useAuth must be used within AuthProvider')
  return context
}
