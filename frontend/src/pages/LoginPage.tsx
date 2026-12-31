import { useState, type FormEvent } from 'react'
import { Link, Navigate, useLocation } from 'react-router-dom'
import { ApiError } from '../api/client'
import { useAuth } from '../auth/AuthContext'

interface FromState {
  from?: string
  notice?: string
}

export function LoginPage() {
  const { user, signIn } = useAuth()
  const state = (useLocation().state ?? {}) as FromState
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  // Once signed in (also if the user opens this page while signed in) go back to where they came from.
  if (user) return <Navigate to={state.from ?? '/'} replace />

  const onSubmit = async (event: FormEvent) => {
    event.preventDefault()
    setBusy(true)
    setError(null)
    try {
      await signIn({ email: email.trim(), password })
    } catch (e) {
      setError(e instanceof ApiError ? e.message : 'Could not sign in. Please try again.')
      setBusy(false)
    }
  }

  return (
    <div className="page page-narrow">
      <h1>Sign in</h1>
      {state.notice && (
        <p className="message message-info" role="status">
          {state.notice}
        </p>
      )}
      <form className="form" onSubmit={onSubmit}>
        <div className="field">
          <label htmlFor="login-email">Email</label>
          <input id="login-email" type="email" autoComplete="email" required maxLength={255} value={email} onChange={(e) => setEmail(e.target.value)} />
        </div>
        <div className="field">
          <label htmlFor="login-password">Password</label>
          <input id="login-password" type="password" autoComplete="current-password" required maxLength={72} value={password} onChange={(e) => setPassword(e.target.value)} />
        </div>
        {error && (
          <p className="message message-error" role="alert">
            {error}
          </p>
        )}
        <button type="submit" className="btn btn-primary" disabled={busy}>
          {busy ? 'Signing in…' : 'Sign in'}
        </button>
      </form>
      <p>
        New to Book Worm? <Link to="/register" state={state}>Create an account</Link>
      </p>
    </div>
  )
}
