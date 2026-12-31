import { useState, type FormEvent } from 'react'
import { Link, Navigate, useLocation } from 'react-router-dom'
import { ApiError } from '../api/client'
import type { ApiErrorDetail } from '../api/types'
import { useAuth } from '../auth/AuthContext'

export function RegisterPage() {
  const { user, register } = useAuth()

  const from = (useLocation().state as { from?: string } | null)?.from
  const [firstName, setFirstName] = useState('')
  const [lastName, setLastName] = useState('')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [details, setDetails] = useState<ApiErrorDetail[]>([])
  const [busy, setBusy] = useState(false)

  if (user) return <Navigate to={from ?? '/'} replace />

  const onSubmit = async (event: FormEvent) => {
    event.preventDefault()
    setBusy(true)
    setError(null)
    setDetails([])
    try {
      await register({ firstName: firstName.trim(), lastName: lastName.trim(), email: email.trim(), password })
    } catch (e) {
      if (e instanceof ApiError) {
        setError(e.message)
        setDetails(e.details)
      } else {
        setError('Could not create the account. Please try again.')
      }
      setBusy(false)
    }
  }

  return (
    <div className="page page-narrow">
      <h1>Create an account</h1>
      <form className="form" onSubmit={onSubmit}>
        <div className="field">
          <label htmlFor="register-first-name">First name</label>
          <input id="register-first-name" type="text" autoComplete="given-name" required maxLength={100} value={firstName} onChange={(e) => setFirstName(e.target.value)} />
        </div>
        <div className="field">
          <label htmlFor="register-last-name">Last name</label>
          <input id="register-last-name" type="text" autoComplete="family-name" required maxLength={100} value={lastName} onChange={(e) => setLastName(e.target.value)} />
        </div>
        <div className="field">
          <label htmlFor="register-email">Email</label>
          <input id="register-email" type="email" autoComplete="email" required maxLength={255} value={email} onChange={(e) => setEmail(e.target.value)} />
        </div>
        <div className="field">
          <label htmlFor="register-password">Password</label>
          <input
            id="register-password"
            type="password"
            autoComplete="new-password"
            required
            minLength={8}
            maxLength={72}
            aria-describedby="register-password-hint"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
          />
          <small id="register-password-hint">8 to 72 characters.</small>
        </div>
        {error && (
          <div className="message message-error" role="alert">
            <p>{error}</p>
            {details.length > 0 && (
              <ul>
                {details.map((detail) => (
                  <li key={detail.field}>
                    {detail.field}: {detail.message}
                  </li>
                ))}
              </ul>
            )}
          </div>
        )}
        <button type="submit" className="btn btn-primary" disabled={busy}>
          {busy ? 'Creating account…' : 'Register'}
        </button>
      </form>
      <p>
        Already have an account? <Link to="/login" state={{ from }}>Sign in</Link>
      </p>
    </div>
  )
}
