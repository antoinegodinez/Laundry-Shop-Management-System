import { useEffect, useState } from 'react'
import { api, errorMessage, peso } from '../api/client'
import { Alert, Field, Loading, PageHeader } from '../components/ui'

const manilaToday = () => new Date().toLocaleDateString('en-CA', { timeZone: 'Asia/Manila' })
const shift = (iso, days) => { const d = new Date(iso + 'T00:00:00'); d.setDate(d.getDate() + days); return d.toLocaleDateString('en-CA') }

const PRESETS = {
  DAILY: { label: 'Daily (last 7 days)', from: () => shift(manilaToday(), -6) },
  WEEKLY: { label: 'Weekly (last 8 weeks)', from: () => shift(manilaToday(), -55) },
  MONTHLY: { label: 'Monthly (last 12 months)', from: () => shift(manilaToday(), -364) },
}

export default function ReportsPage() {
  const [grouping, setGrouping] = useState('DAILY')
  const [from, setFrom] = useState(PRESETS.DAILY.from())
  const [to, setTo] = useState(manilaToday())
  const [report, setReport] = useState(null)
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const [downloading, setDownloading] = useState(false)

  async function run(g = grouping, f = from, t = to) {
    setError('')
    if (!f || !t) return setError('Choose a start and end date.')
    if (t < f) return setError('End date must be on or after the start date.')
    setBusy(true)
    try {
      const { data } = await api.get('/reports', { params: { from: f, to: t, grouping: g } })
      setReport(data)
    } catch (err) {
      setError(errorMessage(err))
    } finally {
      setBusy(false)
    }
  }
  useEffect(() => { run() }, [])  // eslint-disable-line react-hooks/exhaustive-deps

  function preset(g) {
    const f = PRESETS[g].from()
    const t = manilaToday()
    setGrouping(g); setFrom(f); setTo(t)
    run(g, f, t)
  }

  async function downloadCsv() {
    setDownloading(true)
    try {
      const res = await api.get('/reports/csv', { params: { from, to, grouping }, responseType: 'blob' })
      const url = URL.createObjectURL(res.data)
      const a = document.createElement('a')
      a.href = url
      a.download = `lsms-report-${grouping.toLowerCase()}-${from}-to-${to}.csv`
      a.click()
      URL.revokeObjectURL(url)
    } catch (err) {
      setError(errorMessage(err))
    } finally {
      setDownloading(false)
    }
  }

  return (
    <>
      <PageHeader title="Sales & operations reports" subtitle="Orders logged, completed orders, payments collected and unpaid balances."
                  actions={<button className="btn" onClick={downloadCsv} disabled={!report || downloading}>{downloading ? 'Preparing…' : '⬇️ Export CSV'}</button>} />
      <div className="card">
        <div className="row wrap">
          {Object.entries(PRESETS).map(([g, p]) => (
            <button key={g} className={`btn ${grouping === g ? 'btn-primary' : ''}`} onClick={() => preset(g)}>{p.label}</button>
          ))}
        </div>
        <form className="filters" onSubmit={(e) => { e.preventDefault(); run() }}>
          <Field label="From"><input type="date" value={from} onChange={(e) => setFrom(e.target.value)} /></Field>
          <Field label="To"><input type="date" value={to} onChange={(e) => setTo(e.target.value)} /></Field>
          <Field label="Group by">
            <select value={grouping} onChange={(e) => setGrouping(e.target.value)}>
              <option value="DAILY">Day</option><option value="WEEKLY">Week</option><option value="MONTHLY">Month</option>
            </select>
          </Field>
          <button className="btn btn-primary" disabled={busy}>{busy ? 'Loading…' : 'Show report'}</button>
        </form>
        <Alert>{error}</Alert>
      </div>
      {busy && !report && <Loading />}
      {report && (
        <>
          <div className="stats">
            <div className="stat"><span>Orders logged</span><strong>{report.totals.ordersLogged}</strong></div>
            <div className="stat"><span>Completed (claimed)</span><strong>{report.totals.completedOrders}</strong></div>
            <div className="stat"><span>Payments collected</span><strong>{peso(report.totals.paymentsCollected)}</strong></div>
            <div className="stat stat-warning"><span>Unpaid (orders in range)</span><strong>{peso(report.totals.unpaidBalance)}</strong></div>
            <div className="stat stat-danger"><span>All outstanding balances</span><strong>{peso(report.outstandingAllTime)}</strong><small>{report.ordersWithBalance} orders</small></div>
          </div>
          <div className="card">
            <table className="table">
              <thead><tr><th>Period</th><th className="num">Orders logged</th><th className="num">Completed</th><th className="num">Payments collected</th><th className="num">Unpaid balance</th></tr></thead>
              <tbody>
                {report.rows.map((r) => (
                  <tr key={r.period + r.start}><td>{r.period}</td><td className="num">{r.ordersLogged}</td><td className="num">{r.completedOrders}</td>
                    <td className="num">{peso(r.paymentsCollected)}</td><td className="num">{peso(r.unpaidBalance)}</td></tr>
                ))}
              </tbody>
              <tfoot>
                <tr><th>Total</th><th className="num">{report.totals.ordersLogged}</th><th className="num">{report.totals.completedOrders}</th>
                  <th className="num">{peso(report.totals.paymentsCollected)}</th><th className="num">{peso(report.totals.unpaidBalance)}</th></tr>
              </tfoot>
            </table>
          </div>
        </>
      )}
    </>
  )
}
