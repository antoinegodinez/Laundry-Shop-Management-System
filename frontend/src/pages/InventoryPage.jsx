import { useEffect, useState } from 'react'
import { api, dateTime, errorMessage, fieldErrors } from '../api/client'
import { useAuth } from '../context/AuthContext'
import { useToast } from '../context/ToastContext'
import { Alert, Field, Loading, PageHeader } from '../components/ui'

function AdjustForm({ item, onDone }) {
  const notify = useToast()
  const [f, setF] = useState({ type: 'USAGE', quantity: '', note: '' })
  const [errors, setErrors] = useState({})
  const [busy, setBusy] = useState(false)
  async function submit(e) {
    e.preventDefault()
    const qty = parseFloat(f.quantity)
    const errs = {}
    if (!(qty > 0)) errs.quantity = 'Enter a quantity greater than 0.'
    else if (f.type === 'USAGE' && qty > item.stockQty) errs.quantity = `Not enough stock. Only ${item.stockQty} ${item.unit} left.`
    setErrors(errs)
    if (Object.keys(errs).length) return
    setBusy(true)
    try {
      await api.post(`/inventory/${item.id}/adjust`, { ...f, quantity: qty })
      notify(`${f.type === 'RESTOCK' ? 'Restock' : 'Usage'} of ${qty} ${item.unit} recorded for ${item.name}.`)
      onDone()
    } catch (err) {
      setErrors({ ...fieldErrors(err), quantity: fieldErrors(err).quantity || errorMessage(err) })
    } finally {
      setBusy(false)
    }
  }
  return (
    <form className="inline-form" onSubmit={submit} noValidate>
      <select value={f.type} onChange={(e) => setF({ ...f, type: e.target.value })} aria-label="Type">
        <option value="USAGE">Use (−)</option><option value="RESTOCK">Restock (+)</option>
      </select>
      <Field label="" error={errors.quantity}>
        <input type="number" step="0.01" min="0" placeholder={`Qty (${item.unit})`} value={f.quantity} onChange={(e) => setF({ ...f, quantity: e.target.value })} />
      </Field>
      <input placeholder="Note (optional)" value={f.note} onChange={(e) => setF({ ...f, note: e.target.value })} />
      <button className="btn btn-sm btn-primary" disabled={busy}>{busy ? '…' : 'Save'}</button>
      <button type="button" className="btn btn-sm" onClick={onDone}>Cancel</button>
    </form>
  )
}

export default function InventoryPage() {
  const { isManager } = useAuth()
  const notify = useToast()
  const [items, setItems] = useState(null)
  const [history, setHistory] = useState([])
  const [adjusting, setAdjusting] = useState(null)
  const [editing, setEditing] = useState(null)
  const [errors, setErrors] = useState({})
  const [error, setError] = useState('')

  const load = () => {
    api.get('/inventory').then((r) => setItems(r.data)).catch((e) => setError(errorMessage(e)))
    api.get('/inventory/transactions', { params: { limit: 15 } }).then((r) => setHistory(r.data)).catch(() => {})
  }
  useEffect(load, [])

  async function saveItem(e) {
    e.preventDefault()
    const errs = {}
    if (!editing.name.trim()) errs.name = 'Item name is required.'
    if (!editing.unit.trim()) errs.unit = 'Unit is required.'
    if (!(parseFloat(editing.reorderLevel) >= 0)) errs.reorderLevel = 'Reorder level cannot be negative.'
    setErrors(errs)
    if (Object.keys(errs).length) return
    try {
      const body = { name: editing.name, unit: editing.unit, reorderLevel: parseFloat(editing.reorderLevel), stockQty: parseFloat(editing.stockQty) || 0 }
      if (editing.id) await api.put(`/inventory/${editing.id}`, body)
      else await api.post('/inventory', body)
      notify('Item saved.')
      setEditing(null)
      load()
    } catch (err) {
      setErrors(fieldErrors(err))
      setError(errorMessage(err))
    }
  }

  return (
    <>
      <PageHeader title="Consumable inventory" subtitle="Record what you use and what you restock. Items at or below the reorder level are flagged."
                  actions={isManager && <button className="btn btn-primary" onClick={() => { setErrors({}); setEditing({ name: '', unit: '', reorderLevel: '', stockQty: '' }) }}>➕ Add item</button>} />
      <Alert onClose={() => setError('')}>{error}</Alert>
      {editing && (
        <form className="card form" onSubmit={saveItem} noValidate>
          <h2>{editing.id ? 'Edit item settings' : 'Add item'}</h2>
          <div className="grid-3">
            <Field label="Item name" error={errors.name}><input value={editing.name} onChange={(e) => setEditing({ ...editing, name: e.target.value })} /></Field>
            <Field label="Unit" error={errors.unit}><input value={editing.unit} onChange={(e) => setEditing({ ...editing, unit: e.target.value })} placeholder="liters, pieces…" /></Field>
            <Field label="Reorder level" error={errors.reorderLevel}><input type="number" min="0" step="0.01" value={editing.reorderLevel} onChange={(e) => setEditing({ ...editing, reorderLevel: e.target.value })} /></Field>
            {!editing.id && <Field label="Starting stock" error={errors.stockQty}><input type="number" min="0" step="0.01" value={editing.stockQty} onChange={(e) => setEditing({ ...editing, stockQty: e.target.value })} /></Field>}
          </div>
          <div className="row"><button className="btn btn-primary">Save</button><button type="button" className="btn" onClick={() => setEditing(null)}>Cancel</button></div>
        </form>
      )}
      <div className="card">
        {!items ? <Loading /> : (
          <table className="table">
            <thead><tr><th>Item</th><th className="num">In stock</th><th className="num">Reorder at</th><th>Status</th><th>Updated</th><th /></tr></thead>
            <tbody>
              {items.map((i) => (
                <tr key={i.id} className={i.low ? 'row-warning' : ''}>
                  <td><strong>{i.name}</strong></td>
                  <td className="num">{i.stockQty} {i.unit}</td>
                  <td className="num">{i.reorderLevel} {i.unit}</td>
                  <td>{i.low ? <span className="badge badge-danger">Low stock</span> : <span className="badge badge-success">OK</span>}</td>
                  <td className="muted">{dateTime(i.updatedAt)}</td>
                  <td className="actions">
                    {adjusting === i.id ? <AdjustForm item={i} onDone={() => { setAdjusting(null); load() }} /> : (
                      <>
                        <button className="btn btn-sm" onClick={() => setAdjusting(i.id)}>Record use / restock</button>
                        {isManager && <button className="btn btn-sm" onClick={() => { setErrors({}); setEditing({ ...i }) }}>Settings</button>}
                      </>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </div>
      <div className="card">
        <h2>Recent stock movements</h2>
        {history.length === 0 ? <p className="muted">No stock movements recorded yet.</p> : (
          <table className="table">
            <thead><tr><th>When</th><th>Item</th><th>Type</th><th className="num">Change</th><th className="num">Stock after</th><th>By</th><th>Note</th></tr></thead>
            <tbody>
              {history.map((t) => (
                <tr key={t.id}><td>{dateTime(t.createdAt)}</td><td>{t.itemName}</td><td>{t.reason}</td>
                  <td className={`num ${t.changeQty < 0 ? 'text-danger' : 'text-success'}`}>{t.changeQty > 0 ? '+' : ''}{t.changeQty}</td>
                  <td className="num">{t.stockAfter}</td><td>{t.userName}</td><td className="muted">{t.note}</td></tr>
              ))}
            </tbody>
          </table>
        )}
      </div>
    </>
  )
}
