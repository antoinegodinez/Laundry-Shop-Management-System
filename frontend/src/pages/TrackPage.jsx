import { useState } from 'react'
import { Link } from 'react-router-dom'
import { api, dateTime, errorMessage, peso } from '../api/client'
import { Alert, Field } from '../components/ui'

/** Public order lookup (FR-021): tracking code + registered phone number. */
export default function TrackPage() {
  const [code, setCode] = useState('')
  const [phone, setPhone] = useState('')
  const [result, setResult] = useState(null)
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  async function submit(e) {
    e.preventDefault()
    setError('')
    setResult(null)
    if (!code.trim() || phone.replace(/\D/g, '').length < 7) {
      setError('Enter your tracking code and the phone number you registered with.')
      return
    }
    setBusy(true)
    try {
      const { data } = await api.get('/public/track', { params: { code: code.trim(), phone } })
      setResult(data)
    } catch (err) {
      setError(errorMessage(err))
    } finally {
      setBusy(false)
    }
  }

  const current = result ? result.stages.indexOf(result.status) : -1
  return (
    <div className="auth-page">
      <div className="auth-card wide">
        <h1>Track your laundry</h1>
        <p className="muted">Enter the tracking code on your claim slip and your phone number.</p>
        <form onSubmit={submit} className="grid-2" noValidate>
          <Field label="Tracking code"><input value={code} onChange={(e) => setCode(e.target.value)} placeholder="LSMS-261221-0024" /></Field>
          <Field label="Phone number"><input value={phone} onChange={(e) => setPhone(e.target.value)} placeholder="09171234567" /></Field>
          <button className="btn btn-primary" disabled={busy}>{busy ? 'Checking…' : 'Check status'}</button>
        </form>
        <Alert>{error}</Alert>
        {result && (
          <div className="card">
            <h2>Hi {result.customerFirstName}! Order {result.trackingCode}</h2>
            <ol className="stepper">
              {result.stages.map((s, i) => (
                <li key={s} className={i < current ? 'done' : i === current ? 'current' : ''}>{s}</li>
              ))}
            </ol>
            <dl className="kv">
              <dt>Received</dt><dd>{dateTime(result.receivedAt)}</dd>
              <dt>Estimated pickup</dt><dd>{dateTime(result.dueAt)}</dd>
              {result.claimedAt && (<><dt>Claimed</dt><dd>{dateTime(result.claimedAt)}</dd></>)}
              <dt>Balance due</dt><dd><strong>{peso(result.balance)}</strong></dd>
            </dl>
          </div>
        )}
        <p className="center"><Link to="/login">← Back to login</Link></p>
      </div>
    </div>
  )
}
