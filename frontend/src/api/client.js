import axios from 'axios'

// One axios instance for the whole app. The backend URL comes from frontend/.env.
export const api = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080/api',
  timeout: 20000,
})

const TOKEN_KEY = 'lsms.token'
const USER_KEY = 'lsms.user'

export const session = {
  get token() { return localStorage.getItem(TOKEN_KEY) },
  get user() {
    try { return JSON.parse(localStorage.getItem(USER_KEY)) } catch { return null }
  },
  save(token, user) {
    localStorage.setItem(TOKEN_KEY, token)
    localStorage.setItem(USER_KEY, JSON.stringify(user))
  },
  clear() {
    localStorage.removeItem(TOKEN_KEY)
    localStorage.removeItem(USER_KEY)
  },
}

// Attach our login token to every request.
api.interceptors.request.use((config) => {
  const token = session.token
  if (token) config.headers.Authorization = `Bearer ${token}`
  return config
})

// A 401 on a protected call means the 30-minute session expired: go back to the login page.
api.interceptors.response.use(
  (res) => res,
  (err) => {
    const url = err.config?.url || ''
    if (err.response?.status === 401 && !url.startsWith('/auth/')) {
      session.clear()
      window.location.assign('/login?expired=1')
    }
    return Promise.reject(err)
  },
)

/** A message that is safe and useful to show the user for any failed request. */
export function errorMessage(err) {
  if (err?.response?.data?.error) return err.response.data.error
  if (err?.code === 'ECONNABORTED') return 'The server took too long to respond. Please try again.'
  if (!err?.response) return 'Cannot reach the LSMS server. Check that the backend is running.'
  return 'Something went wrong. Please try again.'
}

/** Field-level validation messages from the backend, e.g. { phone: 'Enter a valid contact number' }. */
export function fieldErrors(err) {
  return err?.response?.data?.fields || {}
}

export const peso = (v) =>
  '₱' + Number(v ?? 0).toLocaleString('en-PH', { minimumFractionDigits: 2, maximumFractionDigits: 2 })

export const dateTime = (v) =>
  v ? new Date(v).toLocaleString('en-PH', { timeZone: 'Asia/Manila', dateStyle: 'medium', timeStyle: 'short' }) : '—'

export const STAGES = ['Received', 'Washing', 'Drying', 'Folding/Pressing', 'Ready for Pickup', 'Claimed']
