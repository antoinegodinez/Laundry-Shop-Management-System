import { useEffect, useMemo, useState } from 'react'
import { useNavigate, useSearchParams } from 'react-router-dom'
import { api, errorMessage, fieldErrors, peso } from '../api/client'
import { useToast } from '../context/ToastContext'
import { Alert, Field, Loading, PageHeader } from '../components/ui'
import { CustomerForm } from './CustomersPage'

const newLine = () => ({ key: Math.random(), serviceId: '', quantity: '' })

/** Core feature: order intake with live price preview, optional down payment and receipt email. */
export default function NewOrderPage() {
  const navigate = useNavigate()
  const notify = useToast()
  const [params] = useSearchParams()
  const [services, setServices] = useState(null)
  const [customerQuery, setCustomerQuery] = useState('')
  const [matches, setMatches] = useState([])
  const [customer, setCustomer] = useState(null)
  const [showNewCustomer, setShowNewCustomer] = useState(false)
  const [lines, setLines] = useState([newLine()])
  const [notes, setNotes] = useState('')
  const [payment, setPayment] = useState('')
  const [method, setMethod] = useState('Cash')
  const [sendEmail, setSendEmail] = useState(false)
  const [errors, setErrors] = useState({})
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  useEffect(() => {
    api.get('/services', { params: { activeOnly: true } }).then((r) => setServices(r.data)).catch((e) => setError(errorMessage(e)))
    const preselected = params.get('customer')
    if (preselected) api.get(`/customers/${preselected}`).then((r) => pickCustomer(r.data)).catch(() => {})
  }, [params])

  useEffect(() => {
    if (customer || customerQuery.trim().length < 2) { setMatches([]); return }
    const t = setTimeout(() => api.get('/customers', { params: { q: customerQuery } }).then((r) => setMatches(r.data.slice(0, 6))), 250)
    return () => clearTimeout(t)
  }, [customerQuery, customer])

  function pickCustomer(c) {
    setCustomer(c)
    setSendEmail(!!c.email)
    setShowNewCustomer(false)
    setMatches([])
  }

  const byId = useMemo(() => Object.fromEntries((services || []).map((s) => [s.id, s])), [services])
  const priced = lines.map((l) => {
    const s = byId[l.serviceId]
    const qty = parseFloat(l.quantity)
    if (!s || !(qty > 0)) return { ...l, subtotal: 0 }
    const billed = Math.max(qty, s.minQuantity)
    return { ...l, service: s, billed, subtotal: Math.round(billed * s.unitRate * 100) / 100 }
  })
  const total = priced.reduce((sum, l) => sum + l.subtotal, 0)
  const pay = parseFloat(payment) || 0

  function updateLine(key, patch) {
    setLines(lines.map((l) => (l.key === key ? { ...l, ...patch } : l)))
  }

  function validate() {
    const e = {}
    if (!customer) e.customer = 'Choose or register a customer first.'
    if (!lines.some((l) => l.serviceId)) e.items = 'Add at least one service.'
    lines.forEach((l, i) => {
      if (l.serviceId && !(parseFloat(l.quantity) > 0)) e[`items[${i}].quantity`] = 'Enter a quantity greater than 0.'
    })
    if (payment && (isNaN(pay) || pay < 0)) e.initialPayment = 'Payment cannot be negative.'
    if (pay > total) e.initialPayment = `Payment cannot be more than the total of ${peso(total)}.`
    if (sendEmail && !customer?.email) e.sendEmail = 'This customer has no email address on file.'
    return e
  }

  async function submit(ev) {
    ev.preventDefault()
    const e = validate()
    setErrors(e)
    setError('')
    if (Object.keys(e).length) return
    setBusy(true)
    try {
      const body = {
        customerId: customer.id,
        items: lines.filter((l) => l.serviceId).map((l) => ({ serviceId: l.serviceId, quantity: parseFloat(l.quantity) })),
        specialNotes: notes,
        initialPayment: pay > 0 ? pay : null,
        paymentMethod: pay > 0 ? method : null,
        sendEmail,
      }
      const { data } = await api.post('/orders', body)
      notify(`Order ${data.order.trackingCode} created.`)
      navigate(`/orders/${data.order.id}`, { state: { email: data.email, justCreated: true } })
    } catch (err) {
      setError(errorMessage(err))
      setErrors(fieldErrors(err))
    } finally {
      setBusy(false)
    }
  }

  if (!services && !error) return <Loading />

  return (
    <>
      <PageHeader title="New laundry order" subtitle="Weigh the load, pick the services, and the total is computed automatically." />
      <Alert>{error}</Alert>
      <form onSubmit={submit} noValidate className="grid-order">
        <div>
          <section className="card">
            <h2>1. Customer</h2>
            {customer ? (
              <div className="picked">
                <div>
                  <strong>{customer.fullName}</strong> <span className="muted">#{customer.customerNo}</span><br />
                  <span className="muted">{customer.phone}{customer.email ? ` · ${customer.email}` : ' · no email'}</span>
                </div>
                <button type="button" className="btn btn-sm" onClick={() => { setCustomer(null); setCustomerQuery('') }}>Change</button>
              </div>
            ) : (
              <>
                <Field label="Search existing customer" error={errors.customer || errors.customerId}>
                  <input value={customerQuery} onChange={(e) => setCustomerQuery(e.target.value)} placeholder="Name, phone or customer #" />
                </Field>
                {matches.length > 0 && (
                  <ul className="picker">
                    {matches.map((c) => (
                      <li key={c.id}><button type="button" onClick={() => pickCustomer(c)}>
                        <strong>{c.fullName}</strong> <span className="muted">#{c.customerNo} · {c.phone}</span>
                      </button></li>
                    ))}
                  </ul>
                )}
                {!showNewCustomer && <button type="button" className="btn btn-sm" onClick={() => setShowNewCustomer(true)}>➕ Register new customer</button>}
              </>
            )}
          </section>
          {showNewCustomer && !customer && (
            <CustomerForm initial={{ fullName: customerQuery }} onCancel={() => setShowNewCustomer(false)} onSaved={pickCustomer} />
          )}

          <section className="card">
            <h2>2. Services</h2>
            {errors.items && <div className="field-error">{errors.items}</div>}
            {priced.map((l, i) => (
              <div className="line" key={l.key}>
                <Field label="Service" error={errors[`items[${i}].serviceId`]}>
                  <select value={l.serviceId} onChange={(e) => updateLine(l.key, { serviceId: e.target.value })}>
                    <option value="">Choose a service…</option>
                    {services.map((s) => (
                      <option key={s.id} value={s.id}>{s.name} — {peso(s.unitRate)}/{s.pricingUnit} (min {s.minQuantity})</option>
                    ))}
                  </select>
                </Field>
                <Field label={`Quantity (${l.service?.pricingUnit || 'kg / pcs'})`} error={errors[`items[${i}].quantity`]}>
                  <input type="number" min="0" step="0.1" value={l.quantity} onChange={(e) => updateLine(l.key, { quantity: e.target.value })} />
                </Field>
                <div className="line-total">
                  {l.service && l.billed > parseFloat(l.quantity) && <small className="muted">billed as {l.billed} {l.service.pricingUnit} (minimum)</small>}
                  <strong>{peso(l.subtotal)}</strong>
                </div>
                {lines.length > 1 && <button type="button" className="btn btn-sm" aria-label="Remove line" onClick={() => setLines(lines.filter((x) => x.key !== l.key))}>✕</button>}
              </div>
            ))}
            <button type="button" className="btn btn-sm" onClick={() => setLines([...lines, newLine()])}>➕ Add another service</button>
            <Field label="Special garment instructions" error={errors.specialNotes}>
              <textarea rows="2" value={notes} onChange={(e) => setNotes(e.target.value)} placeholder="e.g. Separate whites, no fabric softener" />
            </Field>
          </section>
        </div>

        <aside className="card summary">
          <h2>3. Payment & receipt</h2>
          <dl className="kv">
            <dt>Total</dt><dd className="total">{peso(total)}</dd>
          </dl>
          <Field label="Down payment now (optional)" error={errors.initialPayment}>
            <input type="number" min="0" step="0.01" value={payment} onChange={(e) => setPayment(e.target.value)} placeholder="0.00" />
          </Field>
          {pay > 0 && (
            <Field label="Payment method" error={errors.paymentMethod}>
              <select value={method} onChange={(e) => setMethod(e.target.value)}>
                <option>Cash</option>
                <option>E-Wallet/Bank Transfer</option>
              </select>
            </Field>
          )}
          <dl className="kv">
            <dt>Balance after payment</dt><dd><strong>{peso(Math.max(total - pay, 0))}</strong></dd>
          </dl>
          <label className={`check ${errors.sendEmail ? 'has-error' : ''}`}>
            <input type="checkbox" checked={sendEmail} disabled={!customer} onChange={(e) => setSendEmail(e.target.checked)} />
            Email the claim receipt to the customer
          </label>
          {errors.sendEmail && <div className="field-error">{errors.sendEmail}</div>}
          <button className="btn btn-primary btn-block" disabled={busy}>{busy ? 'Saving order…' : 'Create order'}</button>
        </aside>
      </form>
    </>
  )
}
