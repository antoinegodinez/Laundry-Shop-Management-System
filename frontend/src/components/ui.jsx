/** Small shared UI pieces used by every page. */

export function Field({ label, error, hint, children }) {
  return (
    <label className={`field ${error ? 'has-error' : ''}`}>
      <span className="field-label">{label}</span>
      {children}
      {hint && !error && <span className="field-hint">{hint}</span>}
      {error && <span className="field-error">{error}</span>}
    </label>
  )
}

export function StatusBadge({ status, overdue }) {
  const cls = (status || '').toLowerCase().replace(/[^a-z]+/g, '-')
  return (
    <span className="badge-group">
      <span className={`badge status-${cls}`}>{status}</span>
      {overdue && <span className="badge badge-danger">Overdue</span>}
    </span>
  )
}

export function Loading({ text = 'Loading…' }) {
  return <div className="loading"><span className="spinner" aria-hidden /> {text}</div>
}

export function Alert({ type = 'error', children, onClose }) {
  if (!children) return null
  return (
    <div className={`alert alert-${type}`} role="alert">
      <div>{children}</div>
      {onClose && <button className="link" onClick={onClose} aria-label="Dismiss">✕</button>}
    </div>
  )
}

export function PageHeader({ title, subtitle, actions }) {
  return (
    <div className="page-header no-print">
      <div>
        <h1>{title}</h1>
        {subtitle && <p className="muted">{subtitle}</p>}
      </div>
      {actions && <div className="page-actions">{actions}</div>}
    </div>
  )
}

export function Empty({ children }) {
  return <div className="empty">{children}</div>
}
