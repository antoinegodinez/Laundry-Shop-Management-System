import { useEffect, useState } from 'react'
import { api, dateTime, errorMessage, fieldErrors } from '../api/client'
import { useAuth } from '../context/AuthContext'
import { useToast } from '../context/ToastContext'
import { Alert, Field, Loading, PageHeader } from '../components/ui'

export default function UsersPage() {
  const { user: me } = useAuth()
  const notify = useToast()
  const [list, setList] = useState(null)
  const [form, setForm] = useState(null)
  const [errors, setErrors] = useState({})
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  const load = () => api.get('/users').then((r) => setList(r.data)).catch((e) => setError(errorMessage(e)))
  useEffect(() => { load() }, [])

  async function create(e) {
    e.preventDefault()
    const errs = {}
    if (!/^[A-Za-z0-9._-]{3,40}$/.test(form.username)) errs.username = 'Use 3-40 letters, numbers, dots, dashes or underscores.'
    if (!form.fullName.trim()) errs.fullName = 'Full name is required.'
    if (form.password.length < 8) errs.password = 'Password must be at least 8 characters.'
    setErrors(errs)
    if (Object.keys(errs).length) return
    setBusy(true)
    try {
      await api.post('/users', form)
      notify(`Account "${form.username}" created.`)
      setForm(null)
      load()
    } catch (err) {
      setErrors(fieldErrors(err))
      setError(errorMessage(err))
    } finally {
      setBusy(false)
    }
  }

  async function patch(u, body, message) {
    try {
      await api.patch(`/users/${u.id}`, body)
      notify(message)
      load()
    } catch (err) { setError(errorMessage(err)) }
  }

  function resetPassword(u) {
    const pw = window.prompt(`New password for ${u.username} (at least 8 characters):`)
    if (pw === null) return
    if (pw.length < 8) return setError('Password must be at least 8 characters.')
    patch(u, { newPassword: pw }, `Password reset for ${u.username}.`)
  }

  return (
    <>
      <PageHeader title="Staff accounts" subtitle="Only managers can add staff, change roles, or deactivate accounts."
                  actions={<button className="btn btn-primary" onClick={() => { setErrors({}); setForm({ username: '', fullName: '', role: 'ATTENDANT', password: '' }) }}>➕ Add staff</button>} />
      <Alert onClose={() => setError('')}>{error}</Alert>
      {form && (
        <form className="card form" onSubmit={create} noValidate>
          <h2>New staff account</h2>
          <div className="grid-2">
            <Field label="Username" error={errors.username}><input value={form.username} onChange={(e) => setForm({ ...form, username: e.target.value })} /></Field>
            <Field label="Full name" error={errors.fullName}><input value={form.fullName} onChange={(e) => setForm({ ...form, fullName: e.target.value })} /></Field>
            <Field label="Role" error={errors.role}>
              <select value={form.role} onChange={(e) => setForm({ ...form, role: e.target.value })}>
                <option value="ATTENDANT">Laundry Attendant / Cashier</option><option value="MANAGER">Shop Manager / Owner</option>
              </select>
            </Field>
            <Field label="Temporary password" error={errors.password}><input type="password" autoComplete="new-password" value={form.password} onChange={(e) => setForm({ ...form, password: e.target.value })} /></Field>
          </div>
          <div className="row"><button className="btn btn-primary" disabled={busy}>{busy ? 'Creating…' : 'Create account'}</button><button type="button" className="btn" onClick={() => setForm(null)}>Cancel</button></div>
        </form>
      )}
      <div className="card">
        {!list ? <Loading /> : (
          <table className="table">
            <thead><tr><th>Username</th><th>Name</th><th>Role</th><th>Status</th><th>Last login</th><th /></tr></thead>
            <tbody>
              {list.map((u) => (
                <tr key={u.id} className={u.active ? '' : 'row-muted'}>
                  <td><strong>{u.username}</strong></td>
                  <td>{u.fullName}</td>
                  <td>{u.role === 'MANAGER' ? 'Manager' : 'Attendant'}</td>
                  <td>
                    <span className={`badge ${u.active ? 'badge-success' : ''}`}>{u.active ? 'Active' : 'Deactivated'}</span>
                    {u.locked && <span className="badge badge-danger">Locked</span>}
                  </td>
                  <td className="muted">{dateTime(u.lastLoginAt)}</td>
                  <td className="actions">
                    {u.locked && <button className="btn btn-sm" onClick={() => patch(u, { unlock: true }, `${u.username} unlocked.`)}>Unlock</button>}
                    <button className="btn btn-sm" onClick={() => resetPassword(u)}>Reset password</button>
                    {u.id !== me.id && (
                      <>
                        <button className="btn btn-sm" onClick={() => patch(u, { role: u.role === 'MANAGER' ? 'ATTENDANT' : 'MANAGER' }, 'Role updated.')}>
                          Make {u.role === 'MANAGER' ? 'attendant' : 'manager'}
                        </button>
                        <button className="btn btn-sm" onClick={() => patch(u, { active: !u.active }, u.active ? 'Account deactivated.' : 'Account activated.')}>
                          {u.active ? 'Deactivate' : 'Activate'}
                        </button>
                      </>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </div>
    </>
  )
}
