import { useEffect, useState } from 'react'
import { api, errorMessage, fieldErrors, peso } from '../api/client'
import { useToast } from '../context/ToastContext'
import { Alert, Field, Loading, PageHeader } from '../components/ui'

const EMPTY = { name: '', pricingUnit: 'kg', unitRate: '', minQuantity: '0', turnaroundHours: '24', active: true }

export default function ServicesPage() {
  const notify = useToast()
  const [list, setList] = useState(null)
  const [form, setForm] = useState(null)
  const [errors, setErrors] = useState({})
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  const load = () => api.get('/services').then((r) => setList(r.data)).catch((e) => setError(errorMessage(e)))
  useEffect(() => { load() }, [])

  async function save(e) {
    e.preventDefault()
    const errs = {}
    if (!form.name.trim()) errs.name = 'Service name is required.'
    if (!(parseFloat(form.unitRate) > 0)) errs.unitRate = 'Unit rate must be greater than 0.'
    if (!(parseFloat(form.minQuantity) >= 0)) errs.minQuantity = 'Minimum quantity cannot be negative.'
    if (!(parseInt(form.turnaroundHours) >= 1)) errs.turnaroundHours = 'Turnaround must be at least 1 hour.'
    setErrors(errs)
    if (Object.keys(errs).length) return
    setBusy(true)
    try {
      const body = { ...form, unitRate: parseFloat(form.unitRate), minQuantity: parseFloat(form.minQuantity), turnaroundHours: parseInt(form.turnaroundHours) }
      if (form.id) await api.put(`/services/${form.id}`, body)
      else await api.post('/services', body)
      notify('Service saved.')
      setForm(null)
      load()
    } catch (err) {
      setError(errorMessage(err))
      setErrors(fieldErrors(err))
    } finally {
      setBusy(false)
    }
  }

  async function toggle(s) {
    try {
      await api.put(`/services/${s.id}`, { ...s, active: !s.active })
      notify(s.active ? `"${s.name}" deactivated.` : `"${s.name}" activated.`)
      load()
    } catch (err) { setError(errorMessage(err)) }
  }

  const set = (k) => (e) => setForm({ ...form, [k]: e.target.value })
  return (
    <>
      <PageHeader title="Services & pricing" subtitle="Rates, minimum billable quantity and turnaround time for each service."
                  actions={<button className="btn btn-primary" onClick={() => { setErrors({}); setForm(EMPTY) }}>➕ Add service</button>} />
      <Alert onClose={() => setError('')}>{error}</Alert>
      {form && (
        <form className="card form" onSubmit={save} noValidate>
          <h2>{form.id ? 'Edit service' : 'Add service'}</h2>
          <div className="grid-3">
            <Field label="Service name *" error={errors.name}><input value={form.name} onChange={set('name')} /></Field>
            <Field label="Priced per" error={errors.pricingUnit}>
              <select value={form.pricingUnit} onChange={set('pricingUnit')}><option value="kg">kilogram (kg)</option><option value="piece">piece</option></select>
            </Field>
            <Field label="Rate (₱) *" error={errors.unitRate}><input type="number" step="0.01" min="0" value={form.unitRate} onChange={set('unitRate')} /></Field>
            <Field label="Minimum billable quantity" error={errors.minQuantity} hint="e.g. 3 means 2 kg is billed as 3 kg">
              <input type="number" step="0.1" min="0" value={form.minQuantity} onChange={set('minQuantity')} />
            </Field>
            <Field label="Turnaround (hours)" error={errors.turnaroundHours}><input type="number" min="1" value={form.turnaroundHours} onChange={set('turnaroundHours')} /></Field>
          </div>
          <div className="row">
            <button className="btn btn-primary" disabled={busy}>{busy ? 'Saving…' : 'Save'}</button>
            <button type="button" className="btn" onClick={() => setForm(null)}>Cancel</button>
          </div>
        </form>
      )}
      <div className="card">
        {!list ? <Loading /> : (
          <table className="table">
            <thead><tr><th>Service</th><th className="num">Rate</th><th>Minimum</th><th>Turnaround</th><th>Status</th><th /></tr></thead>
            <tbody>
              {list.map((s) => (
                <tr key={s.id} className={s.active ? '' : 'row-muted'}>
                  <td><strong>{s.name}</strong></td>
                  <td className="num">{peso(s.unitRate)} / {s.pricingUnit}</td>
                  <td>{s.minQuantity} {s.pricingUnit}</td>
                  <td>{s.turnaroundHours} h</td>
                  <td><span className={`badge ${s.active ? 'badge-success' : ''}`}>{s.active ? 'Active' : 'Inactive'}</span></td>
                  <td className="actions">
                    <button className="btn btn-sm" onClick={() => { setErrors({}); setForm({ ...s, unitRate: String(s.unitRate), minQuantity: String(s.minQuantity), turnaroundHours: String(s.turnaroundHours) }) }}>Edit</button>
                    <button className="btn btn-sm" onClick={() => toggle(s)}>{s.active ? 'Deactivate' : 'Activate'}</button>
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
