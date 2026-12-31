import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react'
import { api, SIGNED_OUT_EVENT } from '../api/client'
import type { LoginRequest, RegisterRequest, User } from '../api/types'
import { clearSession, getStoredUser, saveSession, updateStoredUser } from './session'

interface AuthState {
  user: User | null
  signIn: (request: LoginRequest) => Promise<void>
  register: (request: RegisterRequest) => Promise<void>
  signOut: () => Promise<void>
  // The gift points balance changes after a payment or a cancel; the user menu must show the new number.
  setGiftPoints: (giftPoints: number) => void
}

const AuthContext = createContext<AuthState | null>(null)

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<User | null>(getStoredUser)

  // The API client clears the stored token when the server rejects it (for example after 1 hour).
  useEffect(() => {
    const onSignedOut = () => setUser(null)
    window.addEventListener(SIGNED_OUT_EVENT, onSignedOut)
    return () => window.removeEventListener(SIGNED_OUT_EVENT, onSignedOut)
  }, [])

  // The stored copy of the user follows the screen, so the balance is also right after a page reload.
  useEffect(() => {
    if (user) updateStoredUser(user)
  }, [user])

  const setGiftPoints = useCallback((giftPoints: number) => {
    setUser((current) => (current && current.giftPoints !== giftPoints ? { ...current, giftPoints } : current))
  }, [])

  const signIn = useCallback(async (request: LoginRequest) => {
    const result = await api.login(request)
    saveSession(result.accessToken, result.user)
    setUser(result.user)
  }, [])

  // The API creates the account only; the user is then signed in with the same details.
  const register = useCallback(
    async (request: RegisterRequest) => {
      await api.register(request)
      await signIn({ email: request.email, password: request.password })
    },
    [signIn],
  )

  const signOut = useCallback(async () => {
    try {
      await api.logout()
    } catch {
      // Whatever the server says, this browser forgets the token.
    }
    clearSession()
    setUser(null)
  }, [])

  const value = useMemo(
    () => ({ user, signIn, register, signOut, setGiftPoints }),
    [user, signIn, register, signOut, setGiftPoints],
  )
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth(): AuthState {
  const value = useContext(AuthContext)
  if (!value) throw new Error('useAuth must be used inside AuthProvider')
  return value
}
