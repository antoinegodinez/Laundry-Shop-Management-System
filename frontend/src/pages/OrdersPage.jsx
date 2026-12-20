import { useEffect, useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { api, dateTime, errorMessage, peso, STAGES } from '../api/client'
import { Alert, Empty, Loading, PageHeader, StatusBadge } from '../components/ui'

export default function OrdersPage() {
  const [params, setParams] = useSearchParams()
  const q = params.get('q') || ''
  const status = params.get('status') || 'ACTIVE'
  const overdue = params.get('overdue') === 'true'
  const [term, setTerm] = useState(q)
  const [list, setList] = useState(null)
  const [error, setError] = useState('')

  useEffect(() => {
    setList(null)
    api.get('/orders', { params: { q, status: status === 'ALL' ? '' : status, overdue } })
      .then((r) => setList(r.data)).catch((e) => setError(errorMessage(e)))
  }, [q, status, overdue])

  useEffect(() => {
    const t = setTimeout(() => {
      if (term !== q) setParams((p) => { const n = new URLSearchParams(p); term ? n.set('q', term) : n.delete('q'); return n })
    }, 300)
    return () => clearTimeout(t)
  }, [term, q, setParams])

  const setFilter = (k, v) => setParams((p) => { const n = new URLSearchParams(p); n.set(k, v); return n })

  return (
    <>
      <PageHeader title="Orders" subtitle="Find an order by tracking code or customer name."
                  actions={<Link className="btn btn-primary" to="/orders/new">➕ New order</Link>} />
      <div className="card">
        <div className="filters">
          <input className="search" placeholder="Tracking code or customer name" value={term} onChange={(e) => setTerm(e.target.value)} />
          <select value={status} onChange={(e) => setFilter('status', e.target.value)}>
            <option value="ACTIVE">All active (not claimed)</option>
            <option value="ALL">All orders</option>
            {STAGES.map((s) => <option key={s} value={s}>{s}</option>)}
          </select>
          <label className="check"><input type="checkbox" checked={overdue} onChange={(e) => setFilter('overdue', e.target.checked)} /> Overdue only</label>
        </div>
        <Alert>{error}</Alert>
        {!list ? <Loading /> : list.length === 0 ? <Empty>No orders match.</Empty> : (
          <table className="table">
            <thead><tr><th>Tracking code</th><th>Customer</th><th>Status</th><th>Received</th><th>Due</th><th className="num">Total</th><th className="num">Balance</th></tr></thead>
            <tbody>
              {list.map((o) => (
                <tr key={o.id} className={o.overdue ? 'row-danger' : ''}>
                  <td><Link to={`/orders/${o.id}`}><strong>{o.trackingCode}</strong></Link></td>
                  <td>{o.customerName}</td>
                  <td><StatusBadge status={o.status} overdue={o.overdue} /></td>
                  <td>{dateTime(o.receivedAt)}</td>
                  <td>{dateTime(o.dueAt)}</td>
                  <td className="num">{peso(o.total)}</td>
                  <td className={`num ${Number(o.balance) > 0 ? 'text-danger' : ''}`}>{peso(o.balance)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </div>
    </>
  )
}
