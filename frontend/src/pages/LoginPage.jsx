import { useState } from 'react'
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router-dom'
import { GoogleLogin, GoogleOAuthProvider } from '@react-oauth/google'
import { useAuth } from '../context/AuthContext'
import { errorMessage, fieldErrors } from '../api/client'
import { Alert, Field } from '../components/ui'

const GOOGLE_CLIENT_ID = import.meta.env.VITE_GOOGLE_CLIENT_ID

export default function LoginPage() {
  const { login, loginWithGoogle } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const [params] = useSearchParams()
  const [form, setForm] = useState({ username: '', password: '' })
  const [errors, setErrors] = useState({})
  const [error, setError] = useState(params.get('expired') ? 'Your session expired. Please log in again.' : '')
  const [busy, setBusy] = useState(false)
  const [googleBusy, setGoogleBusy] = useState(false)

  const goHome = (user) => navigate(location.state?.from || (user.role === 'CUSTOMER' ? '/my-orders' : '/dashboard'), { replace: true })

  async function submit(e) {
    e.preventDefault()
    const errs = {}
    if (!form.username.trim()) errs.username = 'Username is required.'
    if (!form.password) errs.password = 'Password is required.'
    setErrors(errs)
    if (Object.keys(errs).length) return
    setBusy(true)
    setError('')
    try {
      goHome(await login(form.username.trim(), form.password))
    } catch (err) {
      setError(errorMessage(err))
      setErrors(fieldErrors(err))
    } finally {
      setBusy(false)
    }
  }

  async function onGoogle(response) {
    setGoogleBusy(true)
    setError('')
    try {
      goHome(await loginWithGoogle(response.credential))
    } catch (err) {
      setError(errorMessage(err))
    } finally {
      setGoogleBusy(false)
    }
  }

  return (
    <div className="auth-page">
      <div className="auth-card">
        <div className="auth-brand">
          <img src="/favicon.svg" alt="" width="48" height="48" />
          <div>
            <h1>Laundry Shop Management System</h1>
            <p className="muted">Sign in to continue</p>
          </div>
        </div>

        <Alert onClose={error ? () => setError('') : undefined}>{error}</Alert>

        <h2 className="section-title">Staff login</h2>
        <form onSubmit={submit} noValidate>
          <Field label="Username" error={errors.username}>
            <input autoFocus autoComplete="username" value={form.username}
                   onChange={(e) => setForm({ ...form, username: e.target.value })} />
          </Field>
          <Field label="Password" error={errors.password}>
            <input type="password" autoComplete="current-password" value={form.password}
                   onChange={(e) => setForm({ ...form, password: e.target.value })} />
          </Field>
          <button className="btn btn-primary btn-block" disabled={busy}>
            {busy ? 'Signing in…' : 'Log in'}
          </button>
        </form>

        <div className="divider"><span>Customers</span></div>
        {GOOGLE_CLIENT_ID ? (
          <GoogleOAuthProvider clientId={GOOGLE_CLIENT_ID}>
            <div className="google-box">
              {googleBusy ? <p className="muted">Verifying your Google account…</p> : (
                <GoogleLogin onSuccess={onGoogle}
                             onError={() => setError('Google sign-in was cancelled or failed. Please try again.')}
                             text="signin_with" shape="pill" width="300" />
              )}
              <p className="muted small">Use the email address you gave the counter staff.</p>
            </div>
          </GoogleOAuthProvider>
        ) : (
          <p className="muted small center">Google sign-in is not configured (VITE_GOOGLE_CLIENT_ID is empty).</p>
        )}
        <p className="center"><Link to="/track">Track an order without logging in →</Link></p>
      </div>
    </div>
  )
}
