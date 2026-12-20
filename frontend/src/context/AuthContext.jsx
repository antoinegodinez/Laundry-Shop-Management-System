import { createContext, useCallback, useContext, useMemo, useState } from 'react'
import { api, session } from '../api/client'

const AuthContext = createContext(null)

function tokenExpired(token) {
  try {
    const payload = JSON.parse(atob(token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')))
    return payload.exp * 1000 < Date.now()
  } catch {
    return true
  }
}

export function AuthProvider({ children }) {
  const [user, setUser] = useState(() => {
    const t = session.token
    if (!t || tokenExpired(t)) { session.clear(); return null }
    return session.user
  })

  const finish = useCallback((data) => {
    session.save(data.token, data.user)
    setUser(data.user)
    return data.user
  }, [])

  const login = useCallback(async (username, password) => {
    const { data } = await api.post('/auth/login', { username, password })
    return finish(data)
  }, [finish])

  const loginWithGoogle = useCallback(async (idToken) => {
    const { data } = await api.post('/auth/google', { idToken })
    return finish(data)
  }, [finish])

  const logout = useCallback(() => {
    session.clear()
    setUser(null)
  }, [])

  const value = useMemo(() => ({
    user,
    login,
    loginWithGoogle,
    logout,
    isManager: user?.role === 'MANAGER',
    isStaff: user?.role === 'MANAGER' || user?.role === 'ATTENDANT',
  }), [user, login, loginWithGoogle, logout])

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export const useAuth = () => useContext(AuthContext)
