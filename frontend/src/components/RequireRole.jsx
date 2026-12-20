import { Link, Navigate, useLocation } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'

/** Blocks pages the current role may not open. The backend enforces the same rules on every API call. */
export default function RequireRole({ roles, children }) {
  const { user } = useAuth()
  const location = useLocation()
  if (!user) return <Navigate to="/login" replace state={{ from: location.pathname }} />
  if (!roles.includes(user.role)) {
    return (
      <div className="card access-denied">
        <div className="big-icon" aria-hidden>⛔</div>
        <h2>Access denied</h2>
        <p>Your role (<strong>{user.role}</strong>) is not allowed to open this page.</p>
        <Link className="btn" to="/">Go to my home page</Link>
      </div>
    )
  }
  return children
}
