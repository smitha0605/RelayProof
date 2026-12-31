import { useCallback, useEffect, useMemo, useRef, useState, type ReactNode } from 'react'
import {
  apiRequest,
  refreshCsrfToken,
  registerUnauthorizedHandler,
  type AuthUser,
  type Role,
} from './api'
import { AuthContext } from './auth-context'

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<AuthUser | null>(null)
  const [loading, setLoading] = useState(true)
  const [loadError, setLoadError] = useState<string | null>(null)
  const authStateVersion = useRef(0)

  useEffect(() => {
    let active = true
    const unregisterUnauthorizedHandler = registerUnauthorizedHandler(
      () => authStateVersion.current,
      (requestVersion) => {
        if (!active || authStateVersion.current !== requestVersion) return
        authStateVersion.current += 1
        setUser(null)
        setLoadError(null)
        setLoading(false)
      },
    )
    const requestVersion = authStateVersion.current
    apiRequest<AuthUser>('/auth/me')
      .then((authenticatedUser) => {
        if (active && authStateVersion.current === requestVersion) setUser(authenticatedUser)
      })
      .catch((error: unknown) => {
        if (!active || authStateVersion.current !== requestVersion) return
        if (error instanceof Error && 'status' in error && error.status === 401) {
          setUser(null)
        } else {
          setLoadError(error instanceof Error ? error.message : 'Session could not be loaded.')
        }
      })
      .finally(() => {
        if (active && authStateVersion.current === requestVersion) setLoading(false)
      })
    return () => {
      active = false
      unregisterUnauthorizedHandler()
    }
  }, [])

  const login = useCallback(async (email: string, password: string) => {
    await refreshCsrfToken()
    const authenticatedUser = await apiRequest<AuthUser>('/auth/login', {
      method: 'POST',
      body: JSON.stringify({ email, password }),
    })
    await refreshCsrfToken()
    authStateVersion.current += 1
    setUser(authenticatedUser)
    setLoadError(null)
    setLoading(false)
  }, [])

  const logout = useCallback(async () => {
    await apiRequest<void>('/auth/logout', { method: 'POST' })
    authStateVersion.current += 1
    setUser(null)
  }, [])

  const changePassword = useCallback(async (
    currentPassword: string,
    newPassword: string,
  ) => {
    const updatedUser = await apiRequest<AuthUser>('/auth/password', {
      method: 'POST',
      body: JSON.stringify({ currentPassword, newPassword }),
    })
    authStateVersion.current += 1
    setUser(updatedUser)
  }, [])

  const updateCurrentUserRole = useCallback((userId: string, role: Role) => {
    authStateVersion.current += 1
    setUser((currentUser) => (
      currentUser?.id === userId ? { ...currentUser, role } : currentUser
    ))
  }, [])

  const value = useMemo(() => ({
    user,
    loading,
    loadError,
    login,
    logout,
    changePassword,
    updateCurrentUserRole,
  }), [user, loading, loadError, login, logout, changePassword, updateCurrentUserRole])

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}
