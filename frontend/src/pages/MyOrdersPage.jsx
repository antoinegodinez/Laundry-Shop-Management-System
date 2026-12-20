import { useEffect, useState } from 'react'
import { api, dateTime, errorMessage, peso, STAGES } from '../api/client'
import { useAuth } from '../context/AuthContext'
import { Alert, Empty, Loading, PageHeader, StatusBadge } from '../components/ui'

/** Customer view after Google sign-in: only their own orders (enforced by the backend). */
export default function MyOrdersPage() {
  const { user } = useAuth()
  const [orders, setOrders] = useState(null)
  const [error, setError] = useState('')
  useEffect(() => {
    api.get('/my/orders').then((r) => setOrders(r.data)).catch((e) => setError(errorMessage(e)))
  }, [])
  return (
    <>
      <PageHeader title={`Hi ${user.name.split(' ')[0]}! Your laundry`} subtitle="Status of every order you dropped off with us." />
      <Alert>{error}</Alert>
      {!orders && !error ? <Loading /> : orders?.length === 0 ? <Empty>You have no orders yet.</Empty> : orders?.map((o) => {
        const idx = STAGES.indexOf(o.status)
        return (
          <section className="card" key={o.id}>
            <div className="row between">
              <h2>{o.trackingCode}</h2>
              <StatusBadge status={o.status} />
            </div>
            <ol className="stepper">
              {STAGES.map((s, i) => <li key={s} className={i < idx ? 'done' : i === idx ? 'current' : ''}>{s}</li>)}
            </ol>
            <dl className="kv">
              <dt>Services</dt><dd>{o.items.map((i) => `${i.serviceName} (${i.billedQuantity} ${i.pricingUnit})`).join(', ')}</dd>
              <dt>Received</dt><dd>{dateTime(o.receivedAt)}</dd>
              <dt>Estimated pickup</dt><dd>{dateTime(o.dueAt)}</dd>
              <dt>Total / Paid</dt><dd>{peso(o.total)} / {peso(o.paid)}</dd>
              <dt>Balance due at pickup</dt><dd><strong>{peso(o.balance)}</strong></dd>
            </dl>
          </section>
        )
      })}
    </>
  )
}
