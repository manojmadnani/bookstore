import type { User } from '../api/types'
import { clearPendingOrder } from '../cart/pendingOrder'

// The sign-in token lives in sessionStorage only: it is gone when the tab is closed.
const TOKEN_KEY = 'bookworm.token'
const USER_KEY = 'bookworm.user'

export function getToken(): string | null {
  return sessionStorage.getItem(TOKEN_KEY)
}

export function getStoredUser(): User | null {
  const raw = sessionStorage.getItem(USER_KEY)
  if (!raw || !getToken()) return null
  try {
    return JSON.parse(raw) as User
  } catch {
    return null
  }
}

// Keeps the stored user (for example the gift points balance) in step with the screen, so a page reload shows it.
export function updateStoredUser(user: User): void {
  if (getToken()) sessionStorage.setItem(USER_KEY, JSON.stringify(user))
}

export function saveSession(token: string, user: User): void {
  sessionStorage.setItem(TOKEN_KEY, token)
  sessionStorage.setItem(USER_KEY, JSON.stringify(user))
}

export function clearSession(): void {
  sessionStorage.removeItem(TOKEN_KEY)
  sessionStorage.removeItem(USER_KEY)
  clearPendingOrder()
}
