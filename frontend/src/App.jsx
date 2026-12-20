import { Navigate, Route, Routes } from 'react-router-dom'
import { useAuth } from './context/AuthContext'
import Layout from './components/Layout'
import RequireRole from './components/RequireRole'
import LoginPage from './pages/LoginPage'
import TrackPage from './pages/TrackPage'
import DashboardPage from './pages/DashboardPage'
import CustomersPage from './pages/CustomersPage'
import OrdersPage from './pages/OrdersPage'
import NewOrderPage from './pages/NewOrderPage'
import OrderDetailPage from './pages/OrderDetailPage'
import ServicesPage from './pages/ServicesPage'
import InventoryPage from './pages/InventoryPage'
import ReportsPage from './pages/ReportsPage'
import UsersPage from './pages/UsersPage'
import ProfilePage from './pages/ProfilePage'
import MyOrdersPage from './pages/MyOrdersPage'

const STAFF = ['MANAGER', 'ATTENDANT']
const MANAGER = ['MANAGER']

function Home() {
  const { user } = useAuth()
  if (!user) return <Navigate to="/login" replace />
  return <Navigate to={user.role === 'CUSTOMER' ? '/my-orders' : '/dashboard'} replace />
}

export default function App() {
  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route path="/track" element={<TrackPage />} />
      <Route path="/" element={<Home />} />
      <Route element={<Layout />}>
        <Route path="/dashboard" element={<RequireRole roles={STAFF}><DashboardPage /></RequireRole>} />
        <Route path="/customers" element={<RequireRole roles={STAFF}><CustomersPage /></RequireRole>} />
        <Route path="/orders" element={<RequireRole roles={STAFF}><OrdersPage /></RequireRole>} />
        <Route path="/orders/new" element={<RequireRole roles={STAFF}><NewOrderPage /></RequireRole>} />
        <Route path="/orders/:id" element={<RequireRole roles={STAFF}><OrderDetailPage /></RequireRole>} />
        <Route path="/inventory" element={<RequireRole roles={STAFF}><InventoryPage /></RequireRole>} />
        <Route path="/services" element={<RequireRole roles={MANAGER}><ServicesPage /></RequireRole>} />
        <Route path="/reports" element={<RequireRole roles={MANAGER}><ReportsPage /></RequireRole>} />
        <Route path="/users" element={<RequireRole roles={MANAGER}><UsersPage /></RequireRole>} />
        <Route path="/profile" element={<RequireRole roles={STAFF}><ProfilePage /></RequireRole>} />
        <Route path="/my-orders" element={<RequireRole roles={['CUSTOMER']}><MyOrdersPage /></RequireRole>} />
      </Route>
      <Route path="*" element={<Home />} />
    </Routes>
  )
}
