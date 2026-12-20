import { useState } from 'react'
import { api, errorMessage, fieldErrors } from '../api/client'
import { useAuth } from '../context/AuthContext'
import { useToast } from '../context/ToastContext'
import { Alert, Field, PageHeader } from '../components/ui'

export default function ProfilePage() {
  const { user } = useAuth()
  const notify = useToast()
  const [f, setF] = useState({ currentPassword: '', newPassword: '', confirm: '' })
  const [errors, setErrors] = useState({})
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  async function submit(e) {
    e.preventDefault()
    const errs = {}
    if (!f.currentPassword) errs.currentPassword = 'Current password is required.'
    if (f.newPassword.length < 8) errs.newPassword = 'New password must be at least 8 characters.'
    if (f.confirm !== f.newPassword) errs.confirm = 'Passwords do not match.'
    setErrors(errs)
    if (Object.keys(errs).length) return
    setBusy(true)
    setError('')
    try {
      await api.post('/auth/password', { currentPassword: f.currentPassword, newPassword: f.newPassword })
      notify('Password changed.')
      setF({ currentPassword: '', newPassword: '', confirm: '' })
    } catch (err) {
      setError(errorMessage(err))
      setErrors(fieldErrors(err))
    } finally {
      setBusy(false)
    }
  }

  return (
    <>
      <PageHeader title="My profile" subtitle={`${user.name} · ${user.role}`} />
      <form className="card form narrow" onSubmit={submit} noValidate>
        <h2>Change password</h2>
        <Alert>{error}</Alert>
        <Field label="Current password" error={errors.currentPassword}><input type="password" autoComplete="current-password" value={f.currentPassword} onChange={(e) => setF({ ...f, currentPassword: e.target.value })} /></Field>
        <Field label="New password" error={errors.newPassword}><input type="password" autoComplete="new-password" value={f.newPassword} onChange={(e) => setF({ ...f, newPassword: e.target.value })} /></Field>
        <Field label="Confirm new password" error={errors.confirm}><input type="password" autoComplete="new-password" value={f.confirm} onChange={(e) => setF({ ...f, confirm: e.target.value })} /></Field>
        <button className="btn btn-primary" disabled={busy}>{busy ? 'Saving…' : 'Change password'}</button>
      </form>
    </>
  )
}
