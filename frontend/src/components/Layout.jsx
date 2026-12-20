import { NavLink, Outlet, useNavigate } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'

const NAV = [
  { to: '/dashboard', label: 'Dashboard', icon: '🏠', roles: ['MANAGER', 'ATTENDANT'] },
  { to: '/orders/new', label: 'New Order', icon: '➕', roles: ['MANAGER', 'ATTENDANT'] },
  { to: '/orders', label: 'Orders', icon: '🧺', roles: ['MANAGER', 'ATTENDANT'], end: true },
  { to: '/customers', label: 'Customers', icon: '👥', roles: ['MANAGER', 'ATTENDANT'] },
  { to: '/inventory', label: 'Inventory', icon: '📦', roles: ['MANAGER', 'ATTENDANT'] },
  { to: '/services', label: 'Services & Pricing', icon: '🏷️', roles: ['MANAGER'] },
  { to: '/reports', label: 'Reports', icon: '📊', roles: ['MANAGER'] },
  { to: '/users', label: 'Staff Accounts', icon: '🔑', roles: ['MANAGER'] },
  { to: '/my-orders', label: 'My Orders', icon: '🧺', roles: ['CUSTOMER'] },
]

const ROLE_LABEL = { MANAGER: 'Shop Manager', ATTENDANT: 'Attendant / Cashier', CUSTOMER: 'Customer' }

export default function Layout() {
  const { user, logout } = useAuth()
  const navigate = useNavigate()
  const items = NAV.filter((n) => user && n.roles.includes(user.role))
  return (
    <div className="shell">
      <aside className="sidebar no-print">
        <div className="brand">
          <img src="/favicon.svg" alt="" width="32" height="32" />
          <div>
            <strong>LSMS</strong>
            <small>Laundry Shop</small>
          </div>
        </div>
        <nav>
          {items.map((n) => (
            <NavLink key={n.to} to={n.to} end={n.end}>
              <span aria-hidden>{n.icon}</span> {n.label}
            </NavLink>
          ))}
        </nav>
        {user && (
          <div className="whoami">
            <div className="who-name">{user.name}</div>
            <div className="who-role">{ROLE_LABEL[user.role]}</div>
            <div className="who-actions">
              {user.role !== 'CUSTOMER' && <NavLink to="/profile">Profile</NavLink>}
              <button className="link" onClick={() => { logout(); navigate('/login') }}>Log out</button>
            </div>
          </div>
        )}
      </aside>
      <main className="content">
        <Outlet />
      </main>
    </div>
  )
}
