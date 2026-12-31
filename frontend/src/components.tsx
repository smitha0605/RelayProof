import { useEffect, useRef, useState } from 'react'
import { Link, NavLink, Outlet, Navigate } from 'react-router-dom'
import { useAuth } from './auth-context'

export function AppShell() {
  const { user, logout } = useAuth()
  const [navigationOpen, setNavigationOpen] = useState(false)
  const [logoutError, setLogoutError] = useState<string | null>(null)
  if (!user) return <Navigate to="/login" replace />

  async function handleLogout() {
    setLogoutError(null)
    try {
      await logout()
    } catch (error) {
      setLogoutError(error instanceof Error ? error.message : 'Logout failed.')
    }
  }

  return (
    <div className="app-shell">
      <aside className={`sidebar${navigationOpen ? ' sidebar-open' : ''}`}>
        <div className="sidebar-header">
          <Link className="brand" to="/">
            <span className="brand-mark">R</span>
            <span>RelayProof<small>ENGINEERING OPERATIONS</small></span>
          </Link>
          <button
            className="mobile-nav-toggle"
            type="button"
            aria-expanded={navigationOpen}
            aria-controls="primary-navigation"
            onClick={() => setNavigationOpen((open) => !open)}
          >
            {navigationOpen ? 'Close menu' : 'Menu'}
          </button>
        </div>
        <nav id="primary-navigation" aria-label="Main navigation">
          <NavLink to="/" end onClick={() => setNavigationOpen(false)}>Overview</NavLink>
          <NavLink to="/incidents" onClick={() => setNavigationOpen(false)}>Incidents</NavLink>
          <NavLink to="/pending-handoffs" onClick={() => setNavigationOpen(false)}>My handoffs</NavLink>
          {user.role === 'ADMIN' && <NavLink to="/users" onClick={() => setNavigationOpen(false)}>Team access</NavLink>}
          {user.role === 'ADMIN' && <NavLink to="/audit" onClick={() => setNavigationOpen(false)}>Audit trail</NavLink>}
        </nav>
      </aside>
      <main className="main-panel">
        <header className="topbar">
          <span className="topbar-context">RelayProof <span aria-hidden="true">/</span> Workspace</span>
          <div className="account-controls">
            <span className="avatar" aria-hidden="true">{user.fullName.slice(0, 1).toUpperCase()}</span>
            <span className="user-summary">
              <strong>{user.fullName}</strong>
              <small>{user.role === 'ADMIN' ? 'Administrator' : 'Engineer'}</small>
            </span>
            <button type="button" className="secondary-button sign-out-button" onClick={handleLogout}>Sign out</button>
          </div>
        </header>
        {logoutError && <p className="error-banner shell-error" role="alert">{logoutError}</p>}
        <div className="page-content"><Outlet /></div>
      </main>
    </div>
  )
}

export function LoadingState({ label = 'Loading workspace…' }: { label?: string }) {
  return <p className="state-message" role="status" aria-live="polite">{label}</p>
}

export function ErrorState({ message }: { message: string }) {
  return <p className="error-banner" role="alert">{message}</p>
}

export function EmptyState({ title, detail }: { title: string; detail: string }) {
  return (
    <div className="empty-state">
      <span className="empty-mark">—</span>
      <h3>{title}</h3>
      <p>{detail}</p>
    </div>
  )
}

export function PageHeading({
  eyebrow,
  title,
  detail,
  action,
}: {
  eyebrow: string
  title: string
  detail: string
  action?: React.ReactNode
}) {
  return (
    <div className="page-heading">
      <div>
        <p className="eyebrow">{eyebrow}</p>
        <h1>{title}</h1>
        <p className="page-intro">{detail}</p>
      </div>
      {action}
    </div>
  )
}

export function StatusPill({ children }: { children: string }) {
  return <span className={`status-pill status-${children.toLowerCase()}`}>{children.replaceAll('_', ' ')}</span>
}

export function FormError({ message }: { message: string | null }) {
  return message ? <p className="form-error" role="alert">{message}</p> : null
}

export function FieldError({ id, message }: { id: string; message?: string }) {
  return message ? <span className="field-error" id={id} role="alert">{message}</span> : null
}

export function ConfirmDialog({
  open,
  title,
  detail,
  confirmLabel,
  busy = false,
  danger = false,
  onConfirm,
  onCancel,
}: {
  open: boolean
  title: string
  detail: string
  confirmLabel: string
  busy?: boolean
  danger?: boolean
  onConfirm: () => void
  onCancel: () => void
}) {
  const dialogRef = useRef<HTMLDialogElement>(null)

  useEffect(() => {
    const dialog = dialogRef.current
    if (!dialog) return
    if (open && !dialog.open) dialog.showModal()
    if (!open && dialog.open) dialog.close()
  }, [open])

  return (
    <dialog
      ref={dialogRef}
      className="confirm-dialog"
      aria-labelledby="confirm-dialog-title"
      aria-describedby="confirm-dialog-detail"
      onCancel={(event) => {
        event.preventDefault()
        onCancel()
      }}
    >
      <p className="eyebrow">CONFIRM ACTION</p>
      <h2 id="confirm-dialog-title">{title}</h2>
      <p id="confirm-dialog-detail">{detail}</p>
      <div className="dialog-actions">
        <button type="button" className="secondary-button" disabled={busy} onClick={onCancel}>Cancel</button>
        <button type="button" className={danger ? 'danger-button' : 'primary-button'} disabled={busy} onClick={onConfirm}>
          {busy ? 'Working…' : confirmLabel}
        </button>
      </div>
    </dialog>
  )
}
