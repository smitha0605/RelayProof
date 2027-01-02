import { useEffect, useRef, useState, type FormEvent } from 'react'
import { Link, Navigate, useNavigate, useParams } from 'react-router-dom'
import {
  ApiError,
  apiRequest,
  downloadEvidence,
  type ActivityEvent,
  type AuditEvent,
  type Completeness,
  type Dashboard,
  type Evidence,
  type Handoff,
  type Incident,
  type InvestigationEntry,
  type ManagedUser,
  type Page,
  type TeamMember,
  nextStatuses,
} from './api'
import { useAuth } from './auth-context'
import {
  ConfirmDialog,
  EmptyState,
  ErrorState,
  FieldError,
  FormError,
  LoadingState,
  PageHeading,
  StatusPill,
} from './components'

// /team-members lists active accounts only, so others fall back to a short id.
function actorName(members: TeamMember[], actorId: string | null): string {
  if (!actorId) return 'System'
  return members.find((member) => member.id === actorId)?.fullName ?? actorId.slice(0, 8)
}

function messageOf(error: unknown): string {
  return error instanceof Error ? error.message : 'Something went wrong. Please try again.'
}

function dateLabel(value: string | null | undefined): string {
  return value ? new Date(value).toLocaleString() : '—'
}

function asPage<T>(path: string): Promise<Page<T>> {
  return apiRequest<Page<T>>(path)
}

type IncidentDetailSection = 'entries' | 'evidence' | 'handoffs' | 'timeline' | 'teamMembers'

function SectionLoadError({
  section,
  message,
  onRetry,
}: {
  section: string
  message: string
  onRetry: () => void
}) {
  return (
    <div>
      <ErrorState message={message} />
      <button className="secondary-button" type="button" onClick={onRetry}>Retry {section}</button>
    </div>
  )
}

export function LoginPage() {
  const { user, loading, login } = useAuth()
  const navigate = useNavigate()
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  if (!loading && user) {
    return <Navigate to={user.mustChangePassword ? '/change-password' : '/'} replace />
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setError(null)
    if (!password.trim()) {
      setError('Password must not be blank.')
      return
    }
    if (new TextEncoder().encode(password).length > 72) {
      setError('Password must be no more than 72 UTF-8 bytes.')
      return
    }
    setBusy(true)
    try {
      await login(email.trim(), password)
      const current = await apiRequest<{ mustChangePassword: boolean }>('/auth/me')
      navigate(current.mustChangePassword ? '/change-password' : '/', { replace: true })
    } catch (requestError) {
      setError(messageOf(requestError))
    } finally {
      setBusy(false)
    }
  }

  return (
    <main className="auth-page">
      <section className="auth-card">
        <Link className="brand auth-brand" to="/">
          <span className="brand-mark">R</span><span>RelayProof<small>ENGINEERING OPERATIONS</small></span>
        </Link>
        <p className="eyebrow">SECURE WORKSPACE</p>
        <h1>Welcome back</h1>
        <p className="muted">Sign in to continue your team’s investigations.</p>
        <form onSubmit={submit} className="stack-form">
          <label htmlFor="login-email">Work email</label>
          <input
            id="login-email"
            type="email"
            autoComplete="username"
            required
            maxLength={255}
            value={email}
            onChange={(event) => setEmail(event.target.value)}
          />
          <label htmlFor="login-password">Password</label>
          <input
            id="login-password"
            type="password"
            autoComplete="current-password"
            required
            maxLength={72}
            value={password}
            onChange={(event) => setPassword(event.target.value)}
          />
          <FormError message={error} />
          <button className="primary-button full-width" type="submit" disabled={busy}>
            {busy ? 'Signing in…' : 'Sign in'}
          </button>
        </form>
        <p className="auth-footnote">Access is provisioned by your RelayProof administrator.</p>
      </section>
    </main>
  )
}

export function ChangePasswordPage() {
  const { user, loading, changePassword } = useAuth()
  const navigate = useNavigate()
  const [currentPassword, setCurrentPassword] = useState('')
  const [newPassword, setNewPassword] = useState('')
  const [confirmPassword, setConfirmPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  if (!loading && !user) return <Navigate to="/login" replace />
  if (!loading && user && !user.mustChangePassword) return <Navigate to="/" replace />

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setError(null)
    if (!currentPassword.trim() || !newPassword.trim()) {
      setError('Passwords must not be blank.')
      return
    }
    if (new TextEncoder().encode(currentPassword).length > 72) {
      setError('Current password must be no more than 72 UTF-8 bytes.')
      return
    }
    if (newPassword !== confirmPassword) {
      setError('The new passwords do not match.')
      return
    }
    if (new TextEncoder().encode(newPassword).length > 72) {
      setError('Password must be no more than 72 UTF-8 bytes.')
      return
    }
    setBusy(true)
    try {
      await changePassword(currentPassword, newPassword)
      navigate('/', { replace: true })
    } catch (requestError) {
      setError(messageOf(requestError))
    } finally {
      setBusy(false)
    }
  }

  return (
    <main className="auth-page">
      <section className="auth-card">
        <p className="eyebrow">ACCOUNT SECURITY</p>
        <h1>Set a new password</h1>
        <p className="muted">A password change is required before accessing the workspace.</p>
        <form onSubmit={submit} className="stack-form">
          <label htmlFor="current-password">Temporary password</label>
          <input id="current-password" type="password" autoComplete="current-password" required
            maxLength={72} value={currentPassword} onChange={(event) => setCurrentPassword(event.target.value)} />
          <label htmlFor="new-password">New password</label>
          <input id="new-password" type="password" autoComplete="new-password" minLength={12} maxLength={72} required
            value={newPassword} onChange={(event) => setNewPassword(event.target.value)} />
          <label htmlFor="confirm-password">Confirm new password</label>
          <input id="confirm-password" type="password" autoComplete="new-password" minLength={12} maxLength={72} required
            value={confirmPassword} onChange={(event) => setConfirmPassword(event.target.value)} />
          <small className="field-hint">Use at least 12 characters (maximum 72 UTF-8 bytes).</small>
          <FormError message={error} />
          <button className="primary-button full-width" disabled={busy}>
            {busy ? 'Updating…' : 'Update password'}
          </button>
        </form>
      </section>
    </main>
  )
}

export function DashboardPage() {
  const [dashboard, setDashboard] = useState<Dashboard | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    let active = true
    apiRequest<Dashboard>('/dashboard')
      .then((result) => {
        if (active) setDashboard(result)
      })
      .catch((requestError: unknown) => {
        if (active) setError(messageOf(requestError))
      })
      .finally(() => {
        if (active) setLoading(false)
      })
    return () => { active = false }
  }, [])

  if (loading) return (
    <div className="dashboard-loading">
      <span className="state-message" role="status" aria-live="polite">Loading team overview…</span>
      <div className="metric-grid" aria-hidden="true">
        {Array.from({ length: 3 }, (_, index) => <div className="metric-card" key={index}><span className="skeleton-line skeleton-short" /><strong className="skeleton-line skeleton-number" /><small className="skeleton-line skeleton-medium" /></div>)}
      </div>
      <div className="dashboard-columns" aria-hidden="true">
        <div className="panel skeleton-panel"><span className="skeleton-line skeleton-heading" />{Array.from({ length: 3 }, (_, index) => <span className="skeleton-line" key={index} />)}</div>
        <div className="panel skeleton-panel"><span className="skeleton-line skeleton-heading" />{Array.from({ length: 2 }, (_, index) => <span className="skeleton-line" key={index} />)}</div>
      </div>
    </div>
  )
  if (error) return <ErrorState message={error} />
  if (!dashboard) return null

  return (
    <>
      <PageHeading eyebrow="TEAM PULSE" title="Overview" detail="A live view of incident work and decisions waiting on you." />
      <section className="metric-grid" aria-label="Current team workload">
        <article className="metric-card"><span>Open incidents</span><strong>{dashboard.openIncidents}</strong><small>Active across your team</small></article>
        <article className="metric-card"><span>Investigating</span><strong>{dashboard.investigatingIncidents}</strong><small>Work currently underway</small></article>
        <article className="metric-card"><span>Awaiting your review</span><strong>{dashboard.pendingHandoffs.length}</strong><small>Handoffs assigned to you</small></article>
      </section>
      <div className="dashboard-columns">
        <section className="panel">
          <div className="section-heading"><div><p className="eyebrow">RECENT ACTIVITY</p><h2>Recently updated incidents</h2></div><Link to="/incidents">All incidents →</Link></div>
          {dashboard.recentlyUpdatedIncidents.length === 0
            ? <EmptyState title="No incidents yet" detail="Create an incident to start an investigation." />
            : <IncidentTable incidents={dashboard.recentlyUpdatedIncidents} />}
        </section>
        <section className="panel">
          <div className="section-heading"><div><p className="eyebrow">YOUR QUEUE</p><h2>Pending handoffs</h2></div><Link to="/pending-handoffs">View queue →</Link></div>
          {dashboard.pendingHandoffs.length === 0
            ? <EmptyState title="You’re all caught up" detail="New handoffs addressed to you will appear here." />
            : <HandoffList handoffs={dashboard.pendingHandoffs} />}
        </section>
      </div>
    </>
  )
}

function IncidentTable({ incidents }: { incidents: Incident[] }) {
  return (
    <div className="table-wrap">
      <table>
        <thead><tr><th>Incident</th><th>Severity</th><th>Status</th><th>Updated</th></tr></thead>
        <tbody>{incidents.map((incident) => (
          <tr key={incident.id}>
            <td data-label="Incident"><Link className="table-primary" to={`/incidents/${incident.id}`}>{incident.title}</Link><small>{incident.id.slice(0, 8)}</small></td>
            <td data-label="Severity"><StatusPill>{incident.severity}</StatusPill></td>
            <td data-label="Status"><StatusPill>{incident.status}</StatusPill></td>
            <td data-label="Updated">{dateLabel(incident.updatedAt)}</td>
          </tr>
        ))}</tbody>
      </table>
    </div>
  )
}

function HandoffList({ handoffs }: { handoffs: Handoff[] }) {
  return (
    <ul className="compact-list">
      {handoffs.map((handoff) => (
        <li key={handoff.id}>
          <Link to={`/handoffs/${handoff.id}`}><strong>{handoff.submitterName}</strong><span>Handoff for incident {handoff.incidentId.slice(0, 8)}</span></Link>
          <StatusPill>{handoff.status}</StatusPill>
        </li>
      ))}
    </ul>
  )
}

function PaginationControls({
  page,
  onPageChange,
}: {
  page: Page<unknown>
  onPageChange: (pageNumber: number) => void
}) {
  if (page.totalPages < 2) return null
  return (
    <div className="pagination">
      <span>Page {page.number + 1} of {page.totalPages}</span>
      <div>
        <button type="button" className="secondary-button" disabled={page.number === 0} onClick={() => onPageChange(page.number - 1)}>Previous</button>
        <button type="button" className="secondary-button" disabled={page.number + 1 >= page.totalPages} onClick={() => onPageChange(page.number + 1)}>Next</button>
      </div>
    </div>
  )
}

export function IncidentsPage() {
  const [page, setPage] = useState<Page<Incident> | null>(null)
  const [pageNumber, setPageNumber] = useState(0)
  const [status, setStatus] = useState('')
  const [severity, setSeverity] = useState('')
  const [query, setQuery] = useState('')
  const [filters, setFilters] = useState({ status: '', severity: '', query: '' })
  const [title, setTitle] = useState('')
  const [description, setDescription] = useState('')
  const [newSeverity, setNewSeverity] = useState<Incident['severity']>('MEDIUM')
  const [error, setError] = useState<string | null>(null)
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({})
  const [loading, setLoading] = useState(true)
  const [busy, setBusy] = useState(false)
  const navigate = useNavigate()

  useEffect(() => {
    let active = true
    const params = new URLSearchParams({ page: String(pageNumber), size: '20', sort: 'updatedAt,desc' })
    if (filters.status) params.set('status', filters.status)
    if (filters.severity) params.set('severity', filters.severity)
    if (filters.query) params.set('q', filters.query)
    apiRequest<Page<Incident>>(`/incidents?${params}`)
      .then((result) => {
        if (active) setPage(result)
      })
      .catch((requestError: unknown) => {
        if (active) setError(messageOf(requestError))
      })
      .finally(() => {
        if (active) setLoading(false)
      })
    return () => { active = false }
  }, [filters, pageNumber])

  async function createIncident(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setError(null)
    setFieldErrors({})
    if (!title.trim() || !description.trim()) {
      setFieldErrors({
        ...(!title.trim() ? { title: 'Title must not be blank.' } : {}),
        ...(!description.trim() ? { description: 'Description must not be blank.' } : {}),
      })
      return
    }
    setBusy(true)
    try {
      const created = await apiRequest<Incident>('/incidents', {
        method: 'POST',
        body: JSON.stringify({ title, description, severity: newSeverity }),
      })
      navigate(`/incidents/${created.id}`)
    } catch (requestError) {
      setError(messageOf(requestError))
      if (requestError instanceof ApiError) setFieldErrors(requestError.fields)
    } finally {
      setBusy(false)
    }
  }

  return (
    <>
      <PageHeading eyebrow="INCIDENT REGISTER" title="Incidents" detail="Search, triage and coordinate the work that keeps systems reliable." />
      {error && <ErrorState message={error} />}
      <section className="panel">
        <form className="filter-row" onSubmit={(event) => {
          event.preventDefault()
          setLoading(true)
          setError(null)
          setPageNumber(0)
          setFilters({ status, severity, query: query.trim() })
        }}>
          <label>Search<input aria-label="Search incidents" maxLength={100} value={query} onChange={(event) => setQuery(event.target.value)} placeholder="Title or description" /></label>
          <label>Status<select value={status} onChange={(event) => setStatus(event.target.value)}><option value="">All statuses</option>{['OPEN', 'INVESTIGATING', 'RESOLVED', 'CLOSED'].map((value) => <option key={value}>{value}</option>)}</select></label>
          <label>Severity<select value={severity} onChange={(event) => setSeverity(event.target.value)}><option value="">All severities</option>{['LOW', 'MEDIUM', 'HIGH', 'CRITICAL'].map((value) => <option key={value}>{value}</option>)}</select></label>
          <button className="secondary-button">Apply filters</button>
        </form>
      </section>
      <details className="panel create-panel">
        <summary>Create an incident</summary>
        <form className="stack-form form-grid" onSubmit={createIncident}>
          <label>Title<input required maxLength={180} value={title} aria-invalid={Boolean(fieldErrors.title)} aria-describedby={fieldErrors.title ? 'incident-title-error' : undefined} onChange={(event) => setTitle(event.target.value)} /><FieldError id="incident-title-error" message={fieldErrors.title} /></label>
          <label>Severity<select value={newSeverity} onChange={(event) => setNewSeverity(event.target.value as Incident['severity'])}>{['LOW', 'MEDIUM', 'HIGH', 'CRITICAL'].map((value) => <option key={value}>{value}</option>)}</select></label>
          <label className="span-all">Description<textarea required maxLength={20000} rows={3} value={description} aria-invalid={Boolean(fieldErrors.description)} aria-describedby={fieldErrors.description ? 'incident-description-error' : undefined} onChange={(event) => setDescription(event.target.value)} /><FieldError id="incident-description-error" message={fieldErrors.description} /></label>
          <button className="primary-button" disabled={busy}>{busy ? 'Creating…' : 'Create incident'}</button>
        </form>
      </details>
      <section className="panel">
        <div className="section-heading"><div><p className="eyebrow">TEAM WORK</p><h2>Incident records</h2></div><span className="muted">{page?.totalElements ?? 0} records</span></div>
        {loading ? <LoadingState label="Loading incidents…" /> : page?.content.length
          ? <IncidentTable incidents={page.content} />
          : <EmptyState title="No matching incidents" detail="Adjust the filters or create a new incident." />}
        {page && <PaginationControls page={page} onPageChange={(number) => {
          setLoading(true)
          setPageNumber(number)
        }} />}
      </section>
    </>
  )
}

export function IncidentDetailPage() {
  const { incidentId = '' } = useParams()
  return <IncidentDetailContent key={incidentId} incidentId={incidentId} />
}

function IncidentDetailContent({ incidentId }: { incidentId: string }) {
  const { user } = useAuth()
  const [incident, setIncident] = useState<Incident | null>(null)
  const [entries, setEntries] = useState<InvestigationEntry[]>([])
  const [evidence, setEvidence] = useState<Evidence[]>([])
  const evidenceFileInput = useRef<HTMLInputElement>(null)
  const [handoffs, setHandoffs] = useState<Handoff[]>([])
  const [timeline, setTimeline] = useState<ActivityEvent[]>([])
  const [teamMembers, setTeamMembers] = useState<TeamMember[]>([])
  const [sectionLoading, setSectionLoading] = useState<Record<IncidentDetailSection, boolean>>({
    entries: true,
    evidence: true,
    handoffs: true,
    timeline: true,
    teamMembers: true,
  })
  const [sectionErrors, setSectionErrors] = useState<Partial<Record<IncidentDetailSection, string>>>({})
  const [entryType, setEntryType] = useState<InvestigationEntry['type']>('FINDING')
  const [content, setContent] = useState('')
  const [outcome, setOutcome] = useState('')
  const [file, setFile] = useState<File | null>(null)
  const [receiverId, setReceiverId] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [feedback, setFeedback] = useState<string | null>(null)
  const [loading, setLoading] = useState(true)
  const [busy, setBusy] = useState(false)
  const [reloadKey, setReloadKey] = useState(0)
  const navigate = useNavigate()

  useEffect(() => {
    let active = true

    function loadSection<T>(
      section: IncidentDetailSection,
      request: Promise<T>,
      onSuccess: (value: T) => void,
    ) {
      void request
        .then((value) => {
          if (!active) return
          onSuccess(value)
          setSectionLoading((current) => ({ ...current, [section]: false }))
          setSectionErrors((current) => {
            const next = { ...current }
            delete next[section]
            return next
          })
        })
        .catch((requestError: unknown) => {
          if (!active) return
          setSectionErrors((current) => ({ ...current, [section]: messageOf(requestError) }))
          setSectionLoading((current) => ({ ...current, [section]: false }))
        })
    }

    apiRequest<Incident>(`/incidents/${incidentId}`)
      .then((currentIncident) => {
        if (active) setIncident(currentIncident)
      })
      .catch((requestError: unknown) => {
        if (active) setError(messageOf(requestError))
      })
      .finally(() => {
        if (active) setLoading(false)
      })

    loadSection('entries', apiRequest<InvestigationEntry[]>(`/incidents/${incidentId}/investigation-entries`), setEntries)
    loadSection('evidence', apiRequest<Evidence[]>(`/incidents/${incidentId}/evidence`), setEvidence)
    loadSection('handoffs', apiRequest<Handoff[]>(`/incidents/${incidentId}/handoffs`), setHandoffs)
    loadSection('timeline', apiRequest<ActivityEvent[]>(`/incidents/${incidentId}/timeline`), setTimeline)
    loadSection('teamMembers', apiRequest<TeamMember[]>('/team-members'), (members) => {
      setTeamMembers(members)
    })

    return () => { active = false }
  }, [incidentId, reloadKey, user?.id])

  function reloadWorkspaceData() {
    setSectionErrors({})
    setSectionLoading({
      entries: true,
      evidence: true,
      handoffs: true,
      timeline: true,
      teamMembers: true,
    })
    setReloadKey((value) => value + 1)
  }

  async function addEntry(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!content.trim() || (entryType === 'ATTEMPT' && !outcome.trim())) {
      setError(entryType === 'ATTEMPT'
        ? 'Investigation content and attempt outcome must not be blank.'
        : 'Investigation content must not be blank.')
      return
    }
    setBusy(true)
    setError(null)
    setFeedback(null)
    try {
      await apiRequest(`/incidents/${incidentId}/investigation-entries`, {
        method: 'POST',
        body: JSON.stringify({ type: entryType, content, outcome: entryType === 'ATTEMPT' ? outcome : null }),
      })
      setContent('')
      setOutcome('')
      reloadWorkspaceData()
      setFeedback('Investigation entry added.')
    } catch (requestError) {
      setError(messageOf(requestError))
    } finally {
      setBusy(false)
    }
  }

  async function uploadEvidence(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!file) return
    setBusy(true)
    setError(null)
    setFeedback(null)
    const formData = new FormData()
    formData.append('file', file)
    try {
      await apiRequest(`/incidents/${incidentId}/evidence`, { method: 'POST', body: formData })
      if (evidenceFileInput.current) evidenceFileInput.current.value = ''
      setFile(null)
      reloadWorkspaceData()
      setFeedback('Evidence uploaded.')
    } catch (requestError) {
      setError(messageOf(requestError))
    } finally {
      setBusy(false)
    }
  }

  async function createHandoff(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setBusy(true)
    setError(null)
    setFeedback(null)
    try {
      const created = await apiRequest<Handoff>(`/incidents/${incidentId}/handoffs`, {
        method: 'POST',
        body: JSON.stringify({ receiverId }),
      })
      navigate(`/handoffs/${created.id}`)
    } catch (requestError) {
      setError(messageOf(requestError))
    } finally {
      setBusy(false)
    }
  }

  async function updateIncident(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!incident) return
    setError(null)
    setFeedback(null)
    const form = event.currentTarget
    const formData = new FormData(form)
    if (!String(formData.get('title')).trim() || !String(formData.get('description')).trim()) {
      setError('Incident title and description must not be blank.')
      return
    }
    setBusy(true)
    try {
      const updated = await apiRequest<Incident>(`/incidents/${incidentId}`, {
        method: 'PATCH',
        body: JSON.stringify({
          title: String(formData.get('title')),
          description: String(formData.get('description')),
          status: String(formData.get('status')),
          severity: String(formData.get('severity')),
        }),
      })
      setIncident(updated)
      reloadWorkspaceData()
      setFeedback('Incident details saved.')
    } catch (requestError) {
      setError(messageOf(requestError))
    } finally {
      setBusy(false)
    }
  }

  if (loading) return <LoadingState label="Loading incident workspace…" />
  if (error && !incident) return <ErrorState message={error} />
  if (!incident) return null

  return (
    <>
      <Link to="/incidents" className="back-link">← All incidents</Link>
      <PageHeading eyebrow={`INCIDENT / ${incident.id.slice(0, 8)}`} title={incident.title} detail={`Created ${dateLabel(incident.createdAt)} · Last updated ${dateLabel(incident.updatedAt)}`} />
      {error && <ErrorState message={error} />}
      {feedback && <p className="success-note" role="status">{feedback}</p>}
      <div className="detail-grid">
        <section className="panel">
          <div className="section-heading"><div><p className="eyebrow">OVERVIEW</p><h2>Incident details</h2></div><StatusPill>{incident.status}</StatusPill></div>
          {incident.ownerName && <p className="muted">Owner: <strong>{incident.ownerName}</strong></p>}
          <form className="stack-form" onSubmit={updateIncident}>
            <label>Title<input name="title" defaultValue={incident.title} required maxLength={180} /></label>
            <label>Description<textarea name="description" rows={4} maxLength={20000} defaultValue={incident.description} required /></label>
            <div className="form-grid">
              <label>Status<select name="status" defaultValue={incident.status}>{[incident.status, ...nextStatuses[incident.status]].map((value) => <option key={value}>{value}</option>)}</select></label>
              <label>Severity<select name="severity" defaultValue={incident.severity}>{['LOW', 'MEDIUM', 'HIGH', 'CRITICAL'].map((value) => <option key={value}>{value}</option>)}</select></label>
            </div>
            <button className="secondary-button align-start" disabled={busy}>{busy ? 'Saving…' : 'Save incident'}</button>
          </form>
        </section>
        <section className="panel">
          <div className="section-heading"><div><p className="eyebrow">INVESTIGATION</p><h2>Working notes</h2></div><span className="count-badge">{entries.length}</span></div>
          <form className="stack-form inline-form" onSubmit={addEntry}>
            <label>Entry type<select value={entryType} onChange={(event) => setEntryType(event.target.value as InvestigationEntry['type'])}>{['FINDING', 'HYPOTHESIS', 'ATTEMPT', 'NEXT_STEP'].map((value) => <option key={value}>{value}</option>)}</select></label>
            <label>What did you learn or do?<textarea rows={2} maxLength={20000} required value={content} onChange={(event) => setContent(event.target.value)} /></label>
            {entryType === 'ATTEMPT' && <label>Outcome<textarea rows={2} maxLength={20000} required value={outcome} onChange={(event) => setOutcome(event.target.value)} /></label>}
            <button className="primary-button" disabled={busy}>{busy ? 'Adding…' : 'Add entry'}</button>
          </form>
          <div className="timeline-list">
            {sectionErrors.entries && <SectionLoadError section="investigation notes" message={sectionErrors.entries} onRetry={reloadWorkspaceData} />}
            {sectionLoading.entries && entries.length === 0
              ? <LoadingState label="Loading investigation notes…" />
              : entries.length === 0
                ? !sectionErrors.entries && <EmptyState title="No investigation notes" detail="Capture findings, hypotheses, attempts and next steps." />
                : entries.map((entry) => (
              <article className="timeline-item" key={entry.id}>
                <span className="timeline-dot" />
                <div><div className="timeline-meta"><StatusPill>{entry.type}</StatusPill><small>{entry.authorName} · {dateLabel(entry.createdAt)}</small></div><p>{entry.content}</p>{entry.outcome && <p className="muted"><strong>Outcome:</strong> {entry.outcome}</p>}</div>
              </article>
            ))}
          </div>
        </section>
      </div>
      <div className="detail-grid">
        <section className="panel">
          <div className="section-heading"><div><p className="eyebrow">EVIDENCE</p><h2>Supporting files</h2></div><span className="count-badge">{evidence.length}</span></div>
          <form className="upload-row" onSubmit={uploadEvidence}>
            <label className="file-input">Choose file<input ref={evidenceFileInput} type="file" accept=".txt,.log,.csv,.pdf,.png,.jpg,.jpeg" required onChange={(event) => setFile(event.target.files?.[0] ?? null)} /></label>
            <button className="secondary-button" disabled={busy || !file}>{busy ? 'Uploading…' : 'Upload evidence'}</button>
          </form>
          {sectionErrors.evidence && <SectionLoadError section="evidence" message={sectionErrors.evidence} onRetry={reloadWorkspaceData} />}
          {sectionLoading.evidence && evidence.length === 0 && <LoadingState label="Loading evidence…" />}
          <ul className="simple-list">{evidence.map((item) => (
            <li key={item.id}><div><strong>{item.originalFilename}</strong><small>{item.detectedContentType} · {(item.sizeBytes / 1024).toFixed(1)} KB · {dateLabel(item.createdAt)}{item.sha256 && <> · <span title={item.sha256}>SHA-256 {item.sha256.slice(0, 12)}</span></>}</small></div><button className="text-button" onClick={() => downloadEvidence(item.id).catch((downloadError) => setError(messageOf(downloadError)))}>Download</button></li>
          ))}</ul>
          {!sectionLoading.evidence && !sectionErrors.evidence && evidence.length === 0 && <p className="muted">No evidence attached.</p>}
        </section>
        <section className="panel">
          <div className="section-heading"><div><p className="eyebrow">HANDOFFS</p><h2>Transfer history</h2></div><span className="count-badge">{handoffs.length}</span></div>
          {sectionErrors.handoffs && <SectionLoadError section="handoffs" message={sectionErrors.handoffs} onRetry={reloadWorkspaceData} />}
          {sectionLoading.handoffs && handoffs.length === 0 && <LoadingState label="Loading handoffs…" />}
          <ul className="simple-list">{handoffs.map((handoff) => (
            <li key={handoff.id}><Link to={`/handoffs/${handoff.id}`}><strong>{handoff.submitterName} → {handoff.receiverName}</strong><small>Updated {dateLabel(handoff.submittedAt ?? handoff.createdAt)}</small></Link><StatusPill>{handoff.status}</StatusPill></li>
          ))}</ul>
          {!sectionLoading.handoffs && !sectionErrors.handoffs && handoffs.length === 0 && <p className="muted">No handoffs have been prepared.</p>}
          <form className="stack-form handoff-create" onSubmit={createHandoff}>
            {sectionErrors.teamMembers && <SectionLoadError section="team members" message={sectionErrors.teamMembers} onRetry={reloadWorkspaceData} />}
            {sectionLoading.teamMembers && teamMembers.length === 0 && <LoadingState label="Loading team members…" />}
            <label>Prepare a handoff for<select required value={receiverId} onChange={(event) => setReceiverId(event.target.value)}><option value="">Choose a team member</option>{teamMembers.filter((member) => member.id !== user?.id).map((member) => <option key={member.id} value={member.id}>{member.fullName} · {member.role}</option>)}</select></label>
            <button className="primary-button" disabled={busy || !receiverId}>Create handoff draft</button>
          </form>
        </section>
      </div>
      <section className="panel">
        <div className="section-heading"><div><p className="eyebrow">AUDITABLE HISTORY</p><h2>Incident timeline</h2></div></div>
        {sectionErrors.timeline && <SectionLoadError section="timeline" message={sectionErrors.timeline} onRetry={reloadWorkspaceData} />}
        {sectionLoading.timeline && timeline.length === 0 && <LoadingState label="Loading timeline…" />}
        {timeline.length > 0 && <ul className="simple-list">{timeline.map((item) => <li key={item.id}><div><strong>{item.eventType.replaceAll('_', ' ')}</strong><small>{actorName(teamMembers, item.actorId)} · {dateLabel(item.createdAt)}</small></div></li>)}</ul>}
        {!sectionLoading.timeline && !sectionErrors.timeline && timeline.length === 0 && <p className="muted">No recorded activity yet.</p>}
      </section>
    </>
  )
}

export function PendingHandoffsPage() {
  const [handoffs, setHandoffs] = useState<Handoff[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  useEffect(() => {
    let active = true
    apiRequest<Handoff[]>('/dashboard/pending-handoffs')
      .then((result) => {
        if (active) setHandoffs(result)
      })
      .catch((requestError: unknown) => {
        if (active) setError(messageOf(requestError))
      })
      .finally(() => {
        if (active) setLoading(false)
      })
    return () => { active = false }
  }, [])

  return (
    <>
      <PageHeading eyebrow="DECISIONS" title="My handoffs" detail="Review active handoffs assigned to you by your team." />
      {error && <ErrorState message={error} />}
      <section className="panel">
        {loading ? <LoadingState /> : handoffs.length === 0
          ? <EmptyState title="No pending decisions" detail="You’ll see a handoff here when a teammate asks you to review it." />
          : <HandoffList handoffs={handoffs} />}
      </section>
    </>
  )
}

export function HandoffPage() {
  const { handoffId = '' } = useParams()
  return <HandoffPageContent key={handoffId} handoffId={handoffId} />
}

function HandoffPageContent({ handoffId }: { handoffId: string }) {
  const { user } = useAuth()
  const [handoff, setHandoff] = useState<Handoff | null>(null)
  const [associatedIncident, setAssociatedIncident] = useState<Incident | null>(null)
  const [completeness, setCompleteness] = useState<Completeness | null>(null)
  const [teamMembers, setTeamMembers] = useState<TeamMember[]>([])
  const [receiverId, setReceiverId] = useState('')
  const [returnReason, setReturnReason] = useState('')
  const [comment, setComment] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [feedback, setFeedback] = useState<string | null>(null)
  const [loading, setLoading] = useState(true)
  const [busy, setBusy] = useState(false)
  const [reloadKey, setReloadKey] = useState(0)
  const [confirmation, setConfirmation] = useState<'submit' | 'accept' | 'return' | null>(null)

  useEffect(() => {
    let active = true
    apiRequest<Handoff>(`/handoffs/${handoffId}`)
      .then(async (current) => {
        if (!active) return
        setHandoff(current)
        setReceiverId(current.receiverId)
        const [score, currentIncident] = await Promise.all([
          apiRequest<Completeness>(`/handoffs/${handoffId}/completeness`),
          apiRequest<Incident>(`/incidents/${current.incidentId}`),
        ])
        if (active) {
          setCompleteness(score)
          setAssociatedIncident(currentIncident)
        }
        if (active && (current.status === 'DRAFT' || current.status === 'RETURNED')) {
          const members = await apiRequest<TeamMember[]>('/team-members')
          if (active) setTeamMembers(members.filter((member) => member.id !== user?.id))
        }
      })
      .catch((requestError: unknown) => {
        if (active) setError(messageOf(requestError))
      })
      .finally(() => {
        if (active) setLoading(false)
      })
    return () => { active = false }
  }, [handoffId, reloadKey, user?.id])

  async function perform(action: () => Promise<unknown>, successMessage: string) {
    setBusy(true)
    setError(null)
    setFeedback(null)
    try {
      await action()
      setLoading(true)
      setReloadKey((value) => value + 1)
      setFeedback(successMessage)
    } catch (requestError) {
      setError(messageOf(requestError))
    } finally {
      setBusy(false)
    }
  }

  if (loading) return <LoadingState label="Loading handoff context…" />
  if (error && !handoff) return <ErrorState message={error} />
  if (!handoff) return null
  const isSubmitter = user?.id === handoff.submittedBy
  const isReceiver = user?.id === handoff.receiverId
  const editable = isSubmitter && ['DRAFT', 'RETURNED'].includes(handoff.status)

  return (
    <>
      <Link to={`/incidents/${handoff.incidentId}`} className="back-link">← Back to incident</Link>
      <PageHeading eyebrow="RESPONSIBILITY TRANSFER" title="Handoff review" detail={`${handoff.submitterName} → ${handoff.receiverName} · Created ${dateLabel(handoff.createdAt)}`} />
      {error && <ErrorState message={error} />}
      {feedback && <p className="success-note" role="status">{feedback}</p>}
      <div className="handoff-meta" aria-label="Incident and handoff status">
        <p><span>Incident status</span>{associatedIncident ? <StatusPill>{associatedIncident.status}</StatusPill> : <strong>Unavailable</strong>}</p>
        <p><span>Handoff status</span><StatusPill>{handoff.status}</StatusPill></p>
        <p><span>{handoff.status === 'SUBMITTED' ? 'Current decision owner' : 'Designated receiver'}</span><strong>{handoff.receiverName}</strong></p>
      </div>
      <div className="detail-grid">
        <section className="panel">
          <div className="section-heading"><div><p className="eyebrow">READINESS</p><h2>Completeness score</h2></div><strong className="score-value">{completeness?.score ?? handoff.completenessScore ?? '—'}<small>/100</small></strong></div>
            {completeness
              ? <p className={completeness.warning ? 'warning-note' : 'success-note'}>{completeness.warning ? 'Advisory: some handoff context is missing. You can still submit.' : 'All handoff context criteria are present.'}</p>
              : <p className="muted">Completeness details are unavailable. Review the error above before relying on this score.</p>}
          <ul className="criteria-list">{completeness?.criteria.map((criterion) => (
            <li key={criterion.key}><span className={criterion.missingInformation ? 'criterion-empty' : 'criterion-check'}>{criterion.missingInformation ? '○' : '✓'}</span><div><strong>{criterion.label}</strong><small>{criterion.achievedPoints} / {criterion.maximumPoints} points{criterion.missingInformation ? ` · ${criterion.missingInformation}` : ''}</small></div></li>
          ))}</ul>
          {editable && <form className="stack-form handoff-create" onSubmit={(event) => {
            event.preventDefault()
            void perform(async () => {
              await apiRequest(`/handoffs/${handoff.id}`, {
                method: 'PATCH',
                body: JSON.stringify({ receiverId }),
              })
            }, 'Receiver updated.')
          }}>
            <label>Designated receiver<select value={receiverId} onChange={(event) => setReceiverId(event.target.value)}>{teamMembers.map((member) => <option key={member.id} value={member.id}>{member.fullName} · {member.role}</option>)}</select></label>
            <button className="secondary-button" disabled={busy}>Save receiver</button>
          </form>}
          {editable && <button type="button" className="primary-button full-width" disabled={busy} onClick={() => setConfirmation('submit')}>{busy ? 'Submitting…' : handoff.status === 'RETURNED' ? 'Resubmit handoff' : 'Submit for review'}</button>}
        </section>
        <section className="panel">
          <div className="section-heading"><div><p className="eyebrow">REVIEW CONTEXT</p><h2>Submitted snapshot</h2></div></div>
          {handoff.submissionSnapshot
            ? <SnapshotView snapshot={handoff.submissionSnapshot} />
            : <p className="muted">The snapshot is created when this draft is submitted.</p>}
          {handoff.status === 'SUBMITTED' && isReceiver && (
            <div className="decision-panel">
              <label>Optional acceptance note<textarea rows={2} maxLength={4000} value={comment} onChange={(event) => setComment(event.target.value)} /></label>
              <button type="button" className="primary-button" disabled={busy} onClick={() => setConfirmation('accept')}>Accept handoff</button>
              <form className="stack-form" onSubmit={(event) => {
                event.preventDefault()
                if (!returnReason.trim()) {
                  setError('A return reason must not be blank.')
                  return
                }
                setConfirmation('return')
              }}>
                <label>Return with a reason<textarea required minLength={1} maxLength={4000} rows={3} value={returnReason} onChange={(event) => setReturnReason(event.target.value)} /></label>
                <button type="submit" className="danger-button" disabled={busy || !returnReason.trim()}>Return to submitter</button>
              </form>
            </div>
          )}
        </section>
      </div>
      <section className="panel">
        <div className="section-heading"><div><p className="eyebrow">IMMUTABLE HISTORY</p><h2>Submission and decisions</h2></div></div>
        {handoff.events.length === 0 ? <p className="muted">No handoff decisions have been recorded.</p> : <ul className="history-list">{handoff.events.map((item) => <li key={item.id}><div className="history-marker" /><div><div className="timeline-meta"><StatusPill>{item.eventType}</StatusPill><small>{item.actorName} · {dateLabel(item.createdAt)}</small></div>{item.reason && <p>{item.reason}</p>}</div></li>)}</ul>}
      </section>
      <ConfirmDialog
        open={confirmation !== null}
        title={confirmation === 'accept' ? 'Accept this handoff?' : confirmation === 'return' ? 'Return this handoff?' : 'Submit this handoff?'}
        detail={confirmation === 'accept'
          ? 'Accepting records that you are taking responsibility for this investigation.'
          : confirmation === 'return'
            ? 'The handoff will return to its submitter with the reason you provided.'
            : 'Submitting creates an immutable snapshot for the designated receiver to review.'}
        confirmLabel={confirmation === 'accept' ? 'Accept handoff' : confirmation === 'return' ? 'Return handoff' : 'Submit handoff'}
        busy={busy}
        danger={confirmation === 'return'}
        onCancel={() => setConfirmation(null)}
        onConfirm={() => {
          const action = confirmation
          setConfirmation(null)
          if (action === 'submit') {
            void perform(() => apiRequest(`/handoffs/${handoff.id}/submit`, { method: 'POST' }), 'Handoff submitted for review.')
          } else if (action === 'accept') {
            void perform(() => apiRequest(`/handoffs/${handoff.id}/accept`, {
              method: 'POST',
              body: JSON.stringify({ comment: comment || null }),
            }), 'Handoff accepted. Responsibility has been transferred.')
          } else if (action === 'return') {
            void perform(() => apiRequest(`/handoffs/${handoff.id}/return`, {
              method: 'POST',
              body: JSON.stringify({ reason: returnReason }),
            }), 'Handoff returned to the submitter.')
          }
        }}
      />
    </>
  )
}

function SnapshotView({ snapshot }: { snapshot: Record<string, unknown> }) {
  const incident = snapshot.incident as Record<string, unknown> | undefined
  const entries = snapshot.investigationEntries as Record<string, unknown>[] | undefined
  const evidence = snapshot.evidence as Record<string, unknown>[] | undefined
  return (
    <div className="snapshot-view">
      {incident && <article className="snapshot-incident"><p className="eyebrow">{String(incident.severity)} · {String(incident.status)}</p><h3>{String(incident.title)}</h3><p>{String(incident.description)}</p></article>}
      <h3>Investigation entries</h3>
      {!entries?.length ? <p className="muted">No entries at submission.</p> : entries.map((entry, index) => <article className="snapshot-entry" key={String(entry.id ?? index)}><StatusPill>{String(entry.type)}</StatusPill><p>{String(entry.content)}</p>{typeof entry.outcome === 'string' && <small>Outcome: {entry.outcome}</small>}</article>)}
      <h3>Evidence</h3>
      {!evidence?.length ? <p className="muted">No evidence at submission.</p> : <ul className="simple-list">{evidence.map((item, index) => <li key={String(item.id ?? index)}><div><strong>{String(item.filename)}</strong><small>{String(item.contentType)} · {String(item.sizeBytes)} bytes</small></div></li>)}</ul>}
    </div>
  )
}

export function UsersPage() {
  const { user, updateCurrentUserRole } = useAuth()
  const [users, setUsers] = useState<Page<ManagedUser> | null>(null)
  const [pageNumber, setPageNumber] = useState(0)
  const [fullName, setFullName] = useState('')
  const [email, setEmail] = useState('')
  const [role, setRole] = useState<'ADMIN' | 'ENGINEER'>('ENGINEER')
  const [nameDrafts, setNameDrafts] = useState<Record<string, string>>({})
  const [temporaryPassword, setTemporaryPassword] = useState('')
  const [createdCredential, setCreatedCredential] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({})
  const [feedback, setFeedback] = useState<string | null>(null)
  const [loading, setLoading] = useState(true)
  const [busy, setBusy] = useState(false)
  const [savingUserId, setSavingUserId] = useState<string | null>(null)
  const [deactivateTarget, setDeactivateTarget] = useState<ManagedUser | null>(null)

  useEffect(() => {
    let active = true
    apiRequest<Page<ManagedUser>>(`/users?page=${pageNumber}&size=50&sort=createdAt,desc`)
      .then((result) => {
        if (active) setUsers(result)
      })
      .catch((requestError: unknown) => {
        if (active) setError(messageOf(requestError))
      })
      .finally(() => {
        if (active) setLoading(false)
      })
    return () => { active = false }
  }, [pageNumber])

  async function createUser(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!fullName.trim()) {
      setFieldErrors({ fullName: 'Full name must not be blank.' })
      return
    }
    if (temporaryPassword
      && (temporaryPassword.length < 12
        || new TextEncoder().encode(temporaryPassword).length > 72)) {
      setFieldErrors({
        temporaryPassword: 'Temporary password must be at least 12 characters and no more than 72 UTF-8 bytes.',
      })
      return
    }
    setBusy(true)
    setError(null)
    setFieldErrors({})
    setFeedback(null)
    setCreatedCredential(null)
    try {
      const payload = await apiRequest<{ temporaryPassword: string }>('/users', {
        method: 'POST',
        body: JSON.stringify({ fullName, email, role, ...(temporaryPassword ? { temporaryPassword } : {}) }),
      })
      setCreatedCredential(payload.temporaryPassword)
      setFullName('')
      setEmail('')
      setTemporaryPassword('')
      setPageNumber(0)
      const updatedUsers = await asPage<ManagedUser>('/users?page=0&size=50&sort=createdAt,desc')
      setUsers(updatedUsers)
    } catch (requestError) {
      setError(messageOf(requestError))
      if (requestError instanceof ApiError) setFieldErrors(requestError.fields)
    } finally {
      setBusy(false)
    }
  }

  async function toggleActive(target: ManagedUser) {
    setError(null)
    setFeedback(null)
    setSavingUserId(target.id)
    try {
      await apiRequest(`/users/${target.id}`, {
        method: 'PATCH',
        body: JSON.stringify({ active: !target.active }),
      })
      setUsers(await asPage<ManagedUser>(`/users?page=${pageNumber}&size=50&sort=createdAt,desc`))
      setFeedback(target.active ? 'Account deactivated.' : 'Account reactivated.')
    } catch (requestError) {
      setError(messageOf(requestError))
    } finally {
      setSavingUserId(null)
      setDeactivateTarget(null)
    }
  }

  async function updateName(target: ManagedUser) {
    const fullName = nameDrafts[target.id]?.trim()
    if (!fullName) {
      setError('Full name must not be blank.')
      return
    }
    setError(null)
    setFeedback(null)
    setSavingUserId(target.id)
    try {
      await apiRequest(`/users/${target.id}`, {
        method: 'PATCH',
        body: JSON.stringify({ fullName }),
      })
      setUsers(await asPage<ManagedUser>(`/users?page=${pageNumber}&size=50&sort=createdAt,desc`))
      setNameDrafts((drafts) => ({ ...drafts, [target.id]: fullName }))
      setFeedback('Name updated.')
    } catch (requestError) {
      setError(messageOf(requestError))
    } finally {
      setSavingUserId(null)
    }
  }

  async function updateRole(target: ManagedUser, newRole: string) {
    setError(null)
    setFeedback(null)
    setSavingUserId(target.id)
    try {
      const updatedUser = await apiRequest<ManagedUser>(`/users/${target.id}`, {
        method: 'PATCH',
        body: JSON.stringify({ role: newRole }),
      })
      if (updatedUser.id === user?.id) {
        updateCurrentUserRole(updatedUser.id, updatedUser.role)
        setFeedback('Role updated.')
        return
      }
      setUsers(await asPage<ManagedUser>(`/users?page=${pageNumber}&size=50&sort=createdAt,desc`))
      setFeedback('Role updated.')
    } catch (requestError) {
      setError(messageOf(requestError))
    } finally {
      setSavingUserId(null)
    }
  }

  return (
    <>
      <PageHeading eyebrow="ADMINISTRATION" title="Team access" detail="Provision accounts and manage team access. Temporary credentials are shown only once." />
      {error && <ErrorState message={error} />}
      {feedback && <p className="success-note" role="status">{feedback}</p>}
      <section className="panel">
        <div className="section-heading"><div><p className="eyebrow">PROVISIONING</p><h2>Create a team account</h2></div></div>
        <form className="form-grid" onSubmit={createUser}>
          <label>Full name<input required maxLength={120} value={fullName} aria-invalid={Boolean(fieldErrors.fullName)} aria-describedby={fieldErrors.fullName ? 'user-name-error' : undefined} onChange={(event) => setFullName(event.target.value)} /><FieldError id="user-name-error" message={fieldErrors.fullName} /></label>
          <label>Email<input type="email" required maxLength={255} value={email} aria-invalid={Boolean(fieldErrors.email)} aria-describedby={fieldErrors.email ? 'user-email-error' : undefined} onChange={(event) => setEmail(event.target.value)} /><FieldError id="user-email-error" message={fieldErrors.email} /></label>
          <label>Role<select value={role} onChange={(event) => setRole(event.target.value as typeof role)}><option value="ENGINEER">Engineer</option><option value="ADMIN">Administrator</option></select></label>
          <label>Temporary password (optional)<input type="password" minLength={12} maxLength={72} value={temporaryPassword} aria-invalid={Boolean(fieldErrors.temporaryPassword)} aria-describedby={fieldErrors.temporaryPassword ? 'temporary-password-error' : 'temporary-password-hint'} onChange={(event) => setTemporaryPassword(event.target.value)} /><small className="field-hint" id="temporary-password-hint">Leave blank to generate a random credential.</small><FieldError id="temporary-password-error" message={fieldErrors.temporaryPassword} /></label>
          <button className="primary-button span-all align-start" disabled={busy}>{busy ? 'Creating…' : 'Create account'}</button>
        </form>
        {createdCredential && <div className="credential-notice" role="status"><strong>Copy this temporary password now</strong><code>{createdCredential}</code><span>It will not be shown again. The new user must change it at first login.</span></div>}
      </section>
      <section className="panel">
        <div className="section-heading"><div><p className="eyebrow">TEAM DIRECTORY</p><h2>Accounts</h2></div><span className="muted">{users?.totalElements ?? 0} users</span></div>
        {loading ? <LoadingState label="Loading team accounts…" /> : users?.content.length
          ? <div className="table-wrap"><table><thead><tr><th>Member</th><th>Role</th><th>State</th><th>First login</th><th>Actions</th></tr></thead><tbody>{users.content.map((target) => (
            <tr key={target.id}><td data-label="Member"><div className="member-fields"><input aria-label={`Name for ${target.fullName}`} maxLength={120} value={nameDrafts[target.id] ?? target.fullName} onChange={(event) => setNameDrafts((drafts) => ({ ...drafts, [target.id]: event.target.value }))} /><small>{target.email}</small></div></td>
              <td data-label="Role"><select aria-label={`Role for ${target.fullName}`} disabled={savingUserId === target.id} value={target.role} onChange={(event) => updateRole(target, event.target.value)}><option>ENGINEER</option><option>ADMIN</option></select></td>
              <td data-label="State"><StatusPill>{target.active ? 'ACTIVE' : 'INACTIVE'}</StatusPill></td><td data-label="First login">{target.mustChangePassword ? 'Password change required' : 'Ready'}</td>
              <td data-label="Actions"><div className="table-actions"><button type="button" className="text-button" disabled={savingUserId === target.id || !nameDrafts[target.id]?.trim() || nameDrafts[target.id]?.trim() === target.fullName} onClick={() => updateName(target)}>Save name</button><button type="button" className={target.active ? 'text-button danger-text' : 'text-button'} disabled={savingUserId === target.id || (target.role === 'ADMIN' && target.active && users.content.filter((item) => item.active && item.role === 'ADMIN').length === 1)} onClick={() => target.active ? setDeactivateTarget(target) : void toggleActive(target)}>{target.active ? 'Deactivate' : 'Reactivate'}</button></div></td></tr>
          ))}</tbody></table></div>
          : <EmptyState title="No team accounts" detail="Create an account to invite a teammate." />}
        {users && <PaginationControls page={users} onPageChange={(number) => {
          setLoading(true)
          setPageNumber(number)
        }} />}
      </section>
      <ConfirmDialog
        open={deactivateTarget !== null}
        title="Deactivate this account?"
        detail={`${deactivateTarget?.fullName ?? 'This user'} will no longer be able to sign in. Existing audit records will be retained.`}
        confirmLabel="Deactivate account"
        danger
        busy={savingUserId !== null}
        onCancel={() => setDeactivateTarget(null)}
        onConfirm={() => {
          if (deactivateTarget) void toggleActive(deactivateTarget)
        }}
      />
    </>
  )
}

export function AuditPage() {
  const [members, setMembers] = useState<TeamMember[]>([])
  useEffect(() => {
    apiRequest<TeamMember[]>('/team-members')
      .then(setMembers)
      .catch(() => { /* the table still works with short ids */ })
  }, [])
  const [events, setEvents] = useState<Page<AuditEvent> | null>(null)
  const [pageNumber, setPageNumber] = useState(0)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  useEffect(() => {
    let active = true
    apiRequest<Page<AuditEvent>>(`/admin/audit-events?page=${pageNumber}&size=50&sort=createdAt,desc`)
      .then((result) => {
        if (active) setEvents(result)
      })
      .catch((requestError: unknown) => {
        if (active) setError(messageOf(requestError))
      })
      .finally(() => {
        if (active) setLoading(false)
      })
    return () => { active = false }
  }, [pageNumber])

  return (
    <>
      <PageHeading eyebrow="ADMINISTRATION" title="Audit trail" detail="A team-scoped record of important administrative and operational actions." />
      {error && <ErrorState message={error} />}
      <section className="panel">
        {loading ? <LoadingState /> : events?.content.length
          ? <div className="table-wrap"><table><thead><tr><th>Action</th><th>Actor</th><th>Entity</th><th>Time</th></tr></thead><tbody>{events.content.map((event) => <tr key={event.id}><td data-label="Action"><strong className="table-primary">{event.action.replaceAll('_', ' ')}</strong></td><td data-label="Actor">{actorName(members, event.actorId)}</td><td data-label="Entity">{event.entityType} · {event.entityId?.slice(0, 8) ?? '—'}</td><td data-label="Time">{dateLabel(event.createdAt)}</td></tr>)}</tbody></table></div>
          : <EmptyState title="No audit events" detail="Important team actions will be recorded here." />}
        {events && <PaginationControls page={events} onPageChange={(number) => {
          setLoading(true)
          setPageNumber(number)
        }} />}
      </section>
    </>
  )
}
