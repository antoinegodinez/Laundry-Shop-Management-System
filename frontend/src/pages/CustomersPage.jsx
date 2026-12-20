import { useCallback, useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { api, errorMessage, fieldErrors } from '../api/client'
import { useToast } from '../context/ToastContext'
import { Alert, Empty, Field, Loading, PageHeader } from '../components/ui'

const EMPTY = { fullName: '', phone: '', email: '', addressNotes: '' }

export function validateCustomer(f) {
  const e = {}
  if (!f.fullName.trim()) e.fullName = 'Full name is required.'
  if (!/^\+?[0-9][0-9\s-]{6,18}$/.test(f.phone.trim())) e.phone = 'Enter a valid contact number, e.g. 09171234567.'
  if (f.email.trim() && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(f.email.trim())) e.email = 'Enter a valid email address.'
  return e
}

/** Add/edit form, also used inside the New Order page. */
export function CustomerForm({ initial = EMPTY, onSaved, onCancel }) {
  const notify = useToast()
  const [form, setForm] = useState({ ...EMPTY, ...initial, email: initial.email || '', addressNotes: initial.addressNotes || '' })
  const [errors, setErrors] = useState({})
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const set = (k) => (e) => setForm({ ...form, [k]: e.target.value })

  async function submit(e) {
    e.preventDefault()
    const errs = validateCustomer(form)
    setErrors(errs)
    if (Object.keys(errs).length) return
    setBusy(true)
    setError('')
    try {
      const body = { ...form, email: form.email.trim() || null }
      const { data } = initial.id ? await api.put(`/customers/${initial.id}`, body) : await api.post('/customers', body)
      notify(initial.id ? 'Customer updated.' : `Customer #${data.customerNo} registered.`)
      onSaved?.(data)
    } catch (err) {
      setError(errorMessage(err))
      setErrors(fieldErrors(err))
    } finally {
      setBusy(false)
    }
  }

  return (
    <form className="card form" onSubmit={submit} noValidate>
      <h2>{initial.id ? 'Edit customer' : 'Register customer'}</h2>
      <Alert>{error}</Alert>
      <div className="grid-2">
        <Field label="Full name *" error={errors.fullName}><input value={form.fullName} onChange={set('fullName')} /></Field>
        <Field label="Contact number *" error={errors.phone}><input value={form.phone} onChange={set('phone')} placeholder="09171234567" /></Field>
        <Field label="Email (for receipts and Google sign-in)" error={errors.email}><input type="email" value={form.email} onChange={set('email')} /></Field>
        <Field label="Address / garment care notes" error={errors.addressNotes}><input value={form.addressNotes} onChange={set('addressNotes')} /></Field>
      </div>
      <div className="row">
        <button className="btn btn-primary" disabled={busy}>{busy ? 'Saving…' : 'Save customer'}</button>
        {onCancel && <button type="button" className="btn" onClick={onCancel}>Cancel</button>}
      </div>
    </form>
  )
}

export default function CustomersPage() {
  const [q, setQ] = useState('')
  const [list, setList] = useState(null)
  const [error, setError] = useState('')
  const [editing, setEditing] = useState(null)

  const load = useCallback((term) => {
    api.get('/customers', { params: { q: term } }).then((r) => setList(r.data)).catch((e) => setError(errorMessage(e)))
  }, [])
  useEffect(() => {
    const t = setTimeout(() => load(q), 250)
    return () => clearTimeout(t)
  }, [q, load])

  return (
    <>
      <PageHeader title="Customers" subtitle="Search before registering to avoid duplicates."
                  actions={<button className="btn btn-primary" onClick={() => setEditing({})}>➕ Register customer</button>} />
      {editing && <CustomerForm initial={editing} onCancel={() => setEditing(null)} onSaved={() => { setEditing(null); load(q) }} />}
      <div className="card">
        <input className="search" placeholder="Search by name, phone number or customer #" value={q} onChange={(e) => setQ(e.target.value)} />
        <Alert>{error}</Alert>
        {!list ? <Loading /> : list.length === 0 ? <Empty>No customers found.</Empty> : (
          <table className="table">
            <thead><tr><th>#</th><th>Name</th><th>Phone</th><th>Email</th><th>Notes</th><th /></tr></thead>
            <tbody>
              {list.map((c) => (
                <tr key={c.id}>
                  <td>{c.customerNo}</td>
                  <td><strong>{c.fullName}</strong></td>
                  <td>{c.phone}</td>
                  <td>{c.email || <span className="muted">—</span>}</td>
                  <td className="muted">{c.addressNotes}</td>
                  <td className="actions">
                    <button className="btn btn-sm" onClick={() => setEditing(c)}>Edit</button>
                    <Link className="btn btn-sm" to={`/orders/new?customer=${c.id}`}>New order</Link>
                    <Link className="btn btn-sm" to={`/orders?q=${encodeURIComponent(c.fullName)}`}>Orders</Link>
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
