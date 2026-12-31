import { BrowserRouter, Navigate, Outlet, Route, Routes } from 'react-router-dom'
import { AuthProvider } from './auth'
import { useAuth } from './auth-context'
import { AppShell, ErrorState, LoadingState } from './components'
import {
  AuditPage,
  ChangePasswordPage,
  DashboardPage,
  HandoffPage,
  IncidentDetailPage,
  IncidentsPage,
  LoginPage,
  PendingHandoffsPage,
  UsersPage,
} from './pages'

function ProtectedRoutes() {
  const { user, loading, loadError } = useAuth()
  if (loading) return <LoadingState />
  if (loadError) return <ErrorState message={loadError} />
  if (!user) return <Navigate to="/login" replace />
  if (user.mustChangePassword) return <Navigate to="/change-password" replace />
  return <Outlet />
}

function PasswordChangeRoute() {
  const { user, loading, loadError } = useAuth()
  if (loading) return <LoadingState />
  if (loadError) return <ErrorState message={loadError} />
  if (!user) return <Navigate to="/login" replace />
  if (!user.mustChangePassword) return <Navigate to="/" replace />
  return <ChangePasswordPage />
}

function AdminRoute() {
  const { user } = useAuth()
  return user?.role === 'ADMIN' ? <Outlet /> : <Navigate to="/" replace />
}

export default function App() {
  return (
    <AuthProvider>
      <BrowserRouter>
        <Routes>
          <Route path="/login" element={<LoginPage />} />
          <Route path="/change-password" element={<PasswordChangeRoute />} />
          <Route element={<ProtectedRoutes />}>
            <Route element={<AppShell />}>
              <Route index element={<DashboardPage />} />
              <Route path="incidents" element={<IncidentsPage />} />
              <Route path="incidents/:incidentId" element={<IncidentDetailPage />} />
              <Route path="handoffs/:handoffId" element={<HandoffPage />} />
              <Route path="pending-handoffs" element={<PendingHandoffsPage />} />
              <Route element={<AdminRoute />}>
                <Route path="users" element={<UsersPage />} />
                <Route path="audit" element={<AuditPage />} />
              </Route>
              <Route path="*" element={<Navigate to="/" replace />} />
            </Route>
          </Route>
        </Routes>
      </BrowserRouter>
    </AuthProvider>
  )
}
