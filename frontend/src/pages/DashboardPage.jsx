import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { api, dateTime, errorMessage, peso } from '../api/client'
import { useAuth } from '../context/AuthContext'
import { Alert, Empty, Loading, PageHeader, StatusBadge } from '../components/ui'

export default function DashboardPage() {
  const { user, isManager } = useAuth()
  const [data, setData] = useState(null)
  const [health, setHealth] = useState(null)
  const [error, setError] = useState('')

  useEffect(() => {
    api.get('/dashboard').then((r) => setData(r.data)).catch((e) => setError(errorMessage(e)))
    api.get('/health').then((r) => setHealth(r.data)).catch(() => setHealth({ api: 'DOWN', firestore: 'UNKNOWN' }))
  }, [])

  return (
    <>
      <PageHeader title={`Good day, ${user.name.split(' ')[0]}!`} subtitle="Here is what needs attention today."
                  actions={<Link className="btn btn-primary" to="/orders/new">➕ New order</Link>} />
      {health && health.firestore !== 'UP' && <Alert>Database offline: the server cannot reach Firestore right now.</Alert>}
      <Alert>{error}</Alert>
      {!data && !error && <Loading />}
      {data && (
        <>
          {!data.emailConfigured && <Alert type="warning">Receipt email (EmailJS) is not configured on the server. Printing receipts still works.</Alert>}
          <div className="stats">
            <div className="stat"><span>Active orders</span><strong>{data.activeOrders}</strong></div>
            <div className="stat"><span>Ready for pickup</span><strong>{data.readyForPickup}</strong></div>
            <div className="stat"><span>Orders today</span><strong>{data.ordersToday}</strong></div>
            {isManager && <div className="stat"><span>Collected today</span><strong>{peso(data.collectedToday)}</strong></div>}
            <div className={`stat ${data.overdue.length ? 'stat-danger' : ''}`}><span>Overdue</span><strong>{data.overdue.length}</strong></div>
            <div className={`stat ${data.lowStock.length ? 'stat-warning' : ''}`}><span>Low-stock items</span><strong>{data.lowStock.length}</strong></div>
          </div>

          <div className="grid-2 align-start">
            <section className="card">
              <h2>Orders by stage</h2>
              <ul className="bars">
                {Object.entries(data.activeByStatus).map(([stage, count]) => (
                  <li key={stage}>
                    <Link to={`/orders?status=${encodeURIComponent(stage)}`}>{stage}</Link>
                    <span className="bar"><span style={{ width: `${data.activeOrders ? (count / data.activeOrders) * 100 : 0}%` }} /></span>
                    <strong>{count}</strong>
                  </li>
                ))}
              </ul>
            </section>
            <section className="card">
              <h2>Low stock</h2>
              {data.lowStock.length === 0 ? <Empty>All consumables are above their reorder level.</Empty> : (
                <ul className="plain">
                  {data.lowStock.map((i) => (
                    <li key={i.id}><strong>{i.name}</strong> — {i.stockQty} {i.unit} left (reorder at {i.reorderLevel})</li>
                  ))}
                </ul>
              )}
              <Link to="/inventory">Go to inventory →</Link>
            </section>
          </div>

          <section className="card">
            <h2>Overdue orders</h2>
            {data.overdue.length === 0 ? <Empty>No overdue orders. 🎉</Empty> : (
              <table className="table">
                <thead><tr><th>Tracking code</th><th>Customer</th><th>Status</th><th>Was due</th></tr></thead>
                <tbody>
                  {data.overdue.map((o) => (
                    <tr key={o.id}>
                      <td><Link to={`/orders/${o.id}`}>{o.trackingCode}</Link></td>
                      <td>{o.customerName}</td>
                      <td><StatusBadge status={o.status} overdue /></td>
                      <td>{dateTime(o.dueAt)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}
          </section>
        </>
      )}
    </>
  )
}
