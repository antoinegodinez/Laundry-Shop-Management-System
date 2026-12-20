import { useCallback, useEffect, useState } from 'react'
import { Link, useLocation, useParams } from 'react-router-dom'
import { api, dateTime, errorMessage, fieldErrors, peso, STAGES } from '../api/client'
import { useAuth } from '../context/AuthContext'
import { useToast } from '../context/ToastContext'
import { Alert, Field, Loading, PageHeader, StatusBadge } from '../components/ui'

function EmailNotice({ email, onClose }) {
  if (!email || email.status === 'NOT_REQUESTED') return null
  return (
    <Alert type={email.status === 'SENT' ? 'success' : 'warning'} onClose={onClose}>
      {email.status === 'SENT' ? '📧 ' : '⚠️ '}{email.message}
    </Alert>
  )
}

/** Printable claim receipt (FR-014). Only this part is printed. */
function Receipt({ order }) {
  return (
    <div className="receipt print-only">
      <h2>LSMS Laundry Shop — Claim Receipt</h2>
      <p className="receipt-code">{order.trackingCode}</p>
      <p>Customer: <strong>{order.customerName}</strong> ({order.customerPhone})</p>
      <p>Received: {dateTime(order.receivedAt)}<br />Estimated pickup: <strong>{dateTime(order.dueAt)}</strong></p>
      <table>
        <thead><tr><th>Service</th><th>Qty</th><th>Rate</th><th>Subtotal</th></tr></thead>
        <tbody>
          {order.items.map((i, n) => (
            <tr key={n}><td>{i.serviceName}</td><td>{i.billedQuantity} {i.pricingUnit}</td><td>{peso(i.appliedRate)}</td><td>{peso(i.subtotal)}</td></tr>
          ))}
        </tbody>
      </table>
      <p>Total: <strong>{peso(order.total)}</strong><br />Paid: {peso(order.paid)}<br />Balance due: <strong>{peso(order.balance)}</strong></p>
      {order.specialNotes && <p>Notes: {order.specialNotes}</p>}
      <p className="small">Present this slip when claiming. Track online with your tracking code and phone number.</p>
    </div>
  )
}

export default function OrderDetailPage() {
  const { id } = useParams()
  const location = useLocation()
  const { isManager } = useAuth()
  const notify = useToast()
  const [detail, setDetail] = useState(null)
  const [error, setError] = useState('')
  const [email, setEmail] = useState(location.state?.email || null)
  const [pay, setPay] = useState({ amount: '', method: 'Cash' })
  const [payErrors, setPayErrors] = useState({})
  const [override, setOverride] = useState('')
  const [overrideError, setOverrideError] = useState('')
  const [busy, setBusy] = useState('')

  const load = useCallback(() => {
    api.get(`/orders/${id}`).then((r) => setDetail(r.data)).catch((e) => setError(errorMessage(e)))
  }, [id])
  useEffect(load, [load])

  if (error && !detail) return <Alert>{error}</Alert>
  if (!detail) return <Loading />
  const o = detail.order
  const balance = Number(o.balance)
  const claimingWithBalance = o.nextStatus === 'Claimed' && balance > 0

  async function advance() {
    setBusy('advance')
    setError('')
    setOverrideError('')
    try {
      await api.post(`/orders/${id}/advance`, { overrideNote: override || null })
      notify(`Order moved to "${o.nextStatus}".`)
      setOverride('')
      load()
    } catch (err) {
      setError(errorMessage(err))
      setOverrideError(fieldErrors(err).overrideNote || '')
    } finally {
      setBusy('')
    }
  }

  async function recordPayment(e) {
    e.preventDefault()
    const amount = parseFloat(pay.amount)
    const errs = {}
    if (!(amount > 0)) errs.amount = 'Enter an amount greater than 0.'
    else if (amount > balance) errs.amount = `Amount is more than the balance due of ${peso(balance)}.`
    setPayErrors(errs)
    if (Object.keys(errs).length) return
    setBusy('pay')
    setError('')
    try {
      await api.post(`/orders/${id}/payments`, { amount, method: pay.method })
      notify(`Payment of ${peso(amount)} recorded.`)
      setPay({ amount: '', method: pay.method })
      load()
    } catch (err) {
      setError(errorMessage(err))
      setPayErrors(fieldErrors(err))
    } finally {
      setBusy('')
    }
  }

  async function sendEmail() {
    setBusy('email')
    setEmail(null)
    try {
      const { data } = await api.post(`/orders/${id}/email-receipt`)
      setEmail(data)
      load()
    } catch (err) {
      setEmail({ status: 'FAILED', message: errorMessage(err) })
    } finally {
      setBusy('')
    }
  }

  const stageIndex = STAGES.indexOf(o.status)
  return (
    <>
      <PageHeader title={`Order ${o.trackingCode}`} subtitle={`${o.customerName} · ${o.customerPhone}`}
                  actions={<>
                    <button className="btn" onClick={() => window.print()}>🖨️ Print receipt</button>
                    <button className="btn" onClick={sendEmail} disabled={busy === 'email'}>
                      {busy === 'email' ? 'Sending…' : '📧 Email receipt'}
                    </button>
                  </>} />
      <div className="no-print">
        <EmailNotice email={email} onClose={() => setEmail(null)} />
        <Alert onClose={() => setError('')}>{error}</Alert>

        <section className="card">
          <div className="row between">
            <StatusBadge status={o.status} overdue={o.overdue} />
            <span className="muted">Received {dateTime(o.receivedAt)} · Due {dateTime(o.dueAt)}{o.claimedAt && ` · Claimed ${dateTime(o.claimedAt)}`}</span>
          </div>
          <ol className="stepper">
            {STAGES.map((s, i) => <li key={s} className={i < stageIndex ? 'done' : i === stageIndex ? 'current' : ''}>{s}</li>)}
          </ol>
          {o.nextStatus && (
            <div className="advance">
              {claimingWithBalance && (
                <Alert type="warning">
                  Balance of {peso(balance)} is still due. Record the payment below before releasing.
                  {isManager && ' As manager you may release it anyway with an override note.'}
                </Alert>
              )}
              {claimingWithBalance && isManager && (
                <Field label="Manager override note" error={overrideError}>
                  <input value={override} onChange={(e) => setOverride(e.target.value)} placeholder="Reason for releasing with a balance" />
                </Field>
              )}
              <button className="btn btn-primary" onClick={advance} disabled={busy === 'advance'}>
                {busy === 'advance' ? 'Updating…' : o.nextStatus === 'Claimed' ? '✅ Release to customer (Claimed)' : `Move to "${o.nextStatus}" →`}
              </button>
            </div>
          )}
        </section>

        <div className="grid-2 align-start">
          <section className="card">
            <h2>Items</h2>
            <table className="table">
              <thead><tr><th>Service</th><th>Entered</th><th>Billed</th><th className="num">Rate</th><th className="num">Subtotal</th></tr></thead>
              <tbody>
                {o.items.map((i, n) => (
                  <tr key={n}><td>{i.serviceName}</td><td>{i.quantity} {i.pricingUnit}</td><td>{i.billedQuantity} {i.pricingUnit}</td>
                    <td className="num">{peso(i.appliedRate)}</td><td className="num">{peso(i.subtotal)}</td></tr>
                ))}
              </tbody>
            </table>
            {o.specialNotes && <p><strong>Special instructions:</strong> {o.specialNotes}</p>}
            <dl className="kv">
              <dt>Total</dt><dd>{peso(o.total)}</dd>
              <dt>Paid</dt><dd>{peso(o.paid)}</dd>
              <dt>Balance due</dt><dd className={balance > 0 ? 'text-danger total' : 'total'}>{peso(o.balance)}</dd>
            </dl>
          </section>

          <section className="card">
            <h2>Record payment</h2>
            {balance <= 0 ? <p className="text-success">✔ Fully paid.</p> : (
              <form onSubmit={recordPayment} noValidate>
                <Field label="Amount (₱)" error={payErrors.amount}>
                  <input type="number" min="0" step="0.01" value={pay.amount} onChange={(e) => setPay({ ...pay, amount: e.target.value })} />
                </Field>
                <Field label="Method" error={payErrors.method}>
                  <select value={pay.method} onChange={(e) => setPay({ ...pay, method: e.target.value })}>
                    <option>Cash</option><option>E-Wallet/Bank Transfer</option>
                  </select>
                </Field>
                <div className="row">
                  <button className="btn btn-primary" disabled={busy === 'pay'}>{busy === 'pay' ? 'Saving…' : 'Record payment'}</button>
                  <button type="button" className="btn" onClick={() => setPay({ ...pay, amount: String(balance) })}>Pay full balance</button>
                </div>
              </form>
            )}
            <h3>Payment history</h3>
            {detail.payments.length === 0 ? <p className="muted">No payments yet.</p> : (
              <ul className="plain">
                {detail.payments.map((p) => <li key={p.id}>{dateTime(p.paidAt)} — <strong>{peso(p.amount)}</strong> ({p.method}) by {p.receivedByName}</li>)}
              </ul>
            )}
          </section>
        </div>

        <div className="grid-2 align-start">
          <section className="card">
            <h2>Status history</h2>
            <ul className="timeline">
              {detail.statusLog.map((l, n) => (
                <li key={n}><strong>{l.toStatus}</strong> <span className="muted">— {l.changedByName}, {dateTime(l.changedAt)}</span>
                  {l.note && <div className="small">{l.note}</div>}</li>
              ))}
            </ul>
          </section>
          <section className="card">
            <h2>Receipt emails</h2>
            {detail.emails.length === 0 ? <p className="muted">No receipt email sent yet.</p> : (
              <ul className="plain">
                {detail.emails.map((e) => (
                  <li key={e.id}><span className={`badge ${e.status === 'SENT' ? 'badge-success' : 'badge-danger'}`}>{e.status}</span> {e.recipient} <span className="muted">{dateTime(e.attemptedAt)}{e.reason && ` · ${e.reason}`}</span></li>
                ))}
              </ul>
            )}
          </section>
        </div>
        <Link to="/orders">← Back to orders</Link>
      </div>
      <Receipt order={o} />
    </>
  )
}
