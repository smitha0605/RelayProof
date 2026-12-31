import { act, fireEvent, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { Link, MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import App from './App'
import { AuthProvider } from './auth'
import { resetApiStateForTests } from './api'
import { HandoffPage, IncidentDetailPage, IncidentsPage, UsersPage } from './pages'

describe('workflow regressions', () => {
  beforeEach(() => {
    resetApiStateForTests()
  })

  it('clears the file picker after evidence upload so the same file can be selected again', async () => {
    const user = userEvent.setup()
    let uploadCount = 0

    vi.stubGlobal('fetch', vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input)
      const method = init?.method ?? 'GET'

      if (url.endsWith('/auth/me')) return json(authenticatedUser)
      if (url.endsWith('/auth/csrf')) {
        return json({ headerName: 'X-CSRF-TOKEN', token: 'csrf-value' })
      }
      if (url.endsWith('/incidents/incident-1')) return json(incident)
      if (url.endsWith('/investigation-entries')
        || url.endsWith('/handoffs')
        || url.endsWith('/timeline')
        || url.endsWith('/team-members')) {
        return json([])
      }
      if (url.endsWith('/incidents/incident-1/evidence')) {
        if (method === 'POST') {
          uploadCount += 1
          return json(evidence)
        }
        return json(uploadCount > 0 ? [evidence] : [])
      }
      return json({ detail: 'Not found' }, 404)
    }))

    render(
      <MemoryRouter initialEntries={['/incidents/incident-1']}>
        <Routes>
          <Route path="/incidents/:incidentId" element={
            <AuthProvider><IncidentDetailPage /></AuthProvider>
          } />
        </Routes>
      </MemoryRouter>,
    )

    await screen.findByRole('heading', { name: incident.title })
    const fileInput = screen.getByLabelText('Choose file') as HTMLInputElement
    const file = new File(['synthetic evidence'], 'capture.txt', { type: 'text/plain' })

    await user.upload(fileInput, file)
    fireEvent.submit(fileInput.closest('form')!)
    await screen.findByText('Evidence uploaded.')
    expect(fileInput).toHaveValue('')

    await user.upload(fileInput, file)
    fireEvent.submit(fileInput.closest('form')!)
    await waitFor(() => expect(uploadCount).toBe(2))
  })

  it('keeps newer incident search results when an older request finishes later', async () => {
    const user = userEvent.setup()
    let resolveOlderRequest!: (response: Response) => void
    let olderRequests = 0
    const olderRequest = new Promise<Response>((resolve) => {
      resolveOlderRequest = resolve
    })

    vi.stubGlobal('fetch', vi.fn(async (input: RequestInfo | URL) => {
      const requestUrl = new URL(String(input), 'http://localhost')
      const query = requestUrl.searchParams.get('q')
      if (!query) return json(incidentPage('Initial incident'))
      if (query === 'older') {
        olderRequests += 1
        return olderRequest
      }
      if (query === 'newer') return json(incidentPage('Newer result'))
      return json({ detail: 'Not found' }, 404)
    }))

    render(
      <MemoryRouter>
        <IncidentsPage />
      </MemoryRouter>,
    )

    expect(await screen.findByRole('link', { name: 'Initial incident' })).toBeInTheDocument()
    const search = screen.getByRole('textbox', { name: 'Search incidents' })
    await user.type(search, 'older')
    await user.click(screen.getByRole('button', { name: 'Apply filters' }))
    await waitFor(() => expect(olderRequests).toBe(1))

    await user.clear(search)
    await user.type(search, 'newer')
    await user.click(screen.getByRole('button', { name: 'Apply filters' }))
    expect(await screen.findByRole('link', { name: 'Newer result' })).toBeInTheDocument()

    await act(async () => {
      resolveOlderRequest(json(incidentPage('Older result')))
    })
    await waitFor(() => {
      expect(screen.getByRole('link', { name: 'Newer result' })).toBeInTheDocument()
      expect(screen.queryByRole('link', { name: 'Older result' })).not.toBeInTheDocument()
    })
  })

  it('does not show the previous incident while the next incident is loading', async () => {
    const user = userEvent.setup()
    let resolveSecondIncident!: (response: Response) => void
    let secondIncidentRequests = 0
    const secondIncidentResponse = new Promise<Response>((resolve) => {
      resolveSecondIncident = resolve
    })

    vi.stubGlobal('fetch', vi.fn(async (input: RequestInfo | URL) => {
      const url = String(input)
      if (url.endsWith('/auth/me')) return json(authenticatedUser)
      if (url.endsWith('/incidents/incident-1')) {
        return json({ ...incident, title: 'First incident' })
      }
      if (url.endsWith('/incidents/incident-2')) {
        secondIncidentRequests += 1
        return secondIncidentResponse
      }
      if (url.endsWith('/investigation-entries')
        || url.endsWith('/evidence')
        || url.endsWith('/handoffs')
        || url.endsWith('/timeline')
        || url.endsWith('/team-members')) {
        return json([])
      }
      return json({ detail: 'Not found' }, 404)
    }))

    render(
      <MemoryRouter initialEntries={['/incidents/incident-1']}>
        <Routes>
          <Route path="/incidents/:incidentId" element={
            <AuthProvider>
              <>
                <Link to="/incidents/incident-2">Open second incident</Link>
                <IncidentDetailPage />
              </>
            </AuthProvider>
          } />
        </Routes>
      </MemoryRouter>,
    )

    expect(await screen.findByRole('heading', { name: 'First incident' })).toBeInTheDocument()
    await user.click(screen.getByRole('link', { name: 'Open second incident' }))
    await waitFor(() => expect(secondIncidentRequests).toBeGreaterThan(0))

    expect(screen.queryByRole('heading', { name: 'First incident' })).not.toBeInTheDocument()
    expect(screen.getByRole('status')).toHaveTextContent('Loading incident workspace')
    await act(async () => {
      resolveSecondIncident(json({ ...incident, id: 'incident-2', title: 'Second incident' }))
    })
    expect(await screen.findByRole('heading', { name: 'Second incident' })).toBeInTheDocument()
  })

  it('keeps the incident workspace visible when the timeline fails and allows retry', async () => {
    const user = userEvent.setup()
    let timelineRequests = 0
    let retryRequested = false

    vi.stubGlobal('fetch', vi.fn(async (input: RequestInfo | URL) => {
      const url = String(input)

      if (url.endsWith('/auth/me')) return json(authenticatedUser)
      if (url.endsWith('/incidents/incident-1')) return json(incident)
      if (url.endsWith('/investigation-entries')
        || url.endsWith('/evidence')
        || url.endsWith('/handoffs')
        || url.endsWith('/team-members')) {
        return json([])
      }
      if (url.endsWith('/timeline')) {
        timelineRequests += 1
        return retryRequested
          ? json([{
            id: 'activity-1',
            incidentId: 'incident-1',
            actorId: 'user-1',
            eventType: 'INCIDENT_UPDATED',
            safeMetadata: null,
            createdAt: '2026-01-01T10:00:00Z',
          }])
          : json({ detail: 'Timeline service unavailable' }, 503)
      }
      return json({ detail: 'Not found' }, 404)
    }))

    render(
      <MemoryRouter initialEntries={['/incidents/incident-1']}>
        <Routes>
          <Route path="/incidents/:incidentId" element={
            <AuthProvider><IncidentDetailPage /></AuthProvider>
          } />
        </Routes>
      </MemoryRouter>,
    )

    expect(await screen.findByRole('heading', { name: incident.title })).toBeInTheDocument()
    expect(await screen.findByText('Timeline service unavailable')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Retry timeline' })).toBeInTheDocument()

    const requestsBeforeRetry = timelineRequests
    retryRequested = true
    await user.click(screen.getByRole('button', { name: 'Retry timeline' }))
    expect(await screen.findByText('INCIDENT UPDATED')).toBeInTheDocument()
    expect(timelineRequests).toBeGreaterThan(requestsBeforeRetry)
  })

  it('redirects to login when evidence download reports an expired session', async () => {
    const user = userEvent.setup()
    window.history.replaceState({}, '', '/incidents/incident-1')
    vi.stubGlobal('fetch', vi.fn(async (input: RequestInfo | URL) => {
      const url = String(input)

      if (url.endsWith('/auth/me')) return json(authenticatedUser)
      if (url.endsWith('/incidents/incident-1')) return json(incident)
      if (url.endsWith('/investigation-entries')
        || url.endsWith('/handoffs')
        || url.endsWith('/timeline')
        || url.endsWith('/team-members')) {
        return json([])
      }
      if (url.endsWith('/incidents/incident-1/evidence')) return json([evidence])
      if (url.endsWith('/evidence/evidence-1/download')) {
        return json({ detail: 'Authentication required' }, 401)
      }
      return json({ detail: 'Not found' }, 404)
    }))

    render(<App />)
    expect(await screen.findByRole('heading', { name: incident.title })).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Download' }))

    expect(await screen.findByRole('heading', { name: 'Welcome back' })).toBeInTheDocument()
  })

  it('keeps the user directory on its current page after changing a role', async () => {
    const calls: { url: string; init?: RequestInit }[] = []

    vi.stubGlobal('fetch', vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input)
      calls.push({ url, init })

      if (url.endsWith('/auth/me')) return json(authenticatedUser)
      if (url.endsWith('/auth/csrf')) {
        return json({ headerName: 'X-CSRF-TOKEN', token: 'csrf-value' })
      }
      const requestUrl = new URL(url, 'http://localhost')
      if (requestUrl.pathname.endsWith('/users') && requestUrl.searchParams.has('page')) {
        const page = Number(requestUrl.searchParams.get('page'))
        return json(userPage(page))
      }
      if (url.endsWith('/users/user-2') && init?.method === 'PATCH') {
        return json({ ...userPage(2).content[0], role: 'ADMIN' })
      }
      return json({ detail: 'Not found' }, 404)
    }))

    const user = userEvent.setup()
    render(
      <MemoryRouter>
        <AuthProvider><UsersPage /></AuthProvider>
      </MemoryRouter>,
    )

    await screen.findByRole('combobox', { name: 'Role for Member 0' })
    expect(screen.getByRole('textbox', { name: 'Name for Member 0' })).toHaveAttribute('maxLength', '120')
    await user.click(screen.getByRole('button', { name: 'Next' }))
    await screen.findByRole('combobox', { name: 'Role for Member 1' })
    await user.click(screen.getByRole('button', { name: 'Next' }))
    const roleSelect = await screen.findByRole('combobox', { name: 'Role for Member 2' })

    const callsBeforeChange = calls.length
    fireEvent.change(roleSelect, { target: { value: 'ADMIN' } })

    await waitFor(() => {
      expect(calls.slice(callsBeforeChange).map((call) => call.url)).toContain(
        '/api/v1/users?page=2&size=50&sort=createdAt,desc',
      )
    })
  })

  it('matches backend handoff comment and reason length limits', async () => {
    window.history.replaceState({}, '', '/handoffs/handoff-1')
    vi.stubGlobal('fetch', vi.fn(async (input: RequestInfo | URL) => {
      const url = String(input)
      if (url.endsWith('/auth/me')) return json({ ...authenticatedUser, id: 'user-2' })
      if (url.endsWith('/handoffs/handoff-1')) {
        return json({
          id: 'handoff-1',
          incidentId: 'incident-1',
          submittedBy: 'user-1',
          submitterName: 'Engineer One',
          receiverId: 'user-2',
          receiverName: 'Engineer Two',
          status: 'SUBMITTED',
          completenessScore: 80,
          submissionSnapshot: null,
          createdAt: '2026-01-01T10:00:00Z',
          submittedAt: '2026-01-01T10:00:00Z',
          decidedAt: null,
          events: [],
        })
      }
      if (url.endsWith('/completeness')) {
        return json({ score: 80, warning: false, criteria: [] })
      }
      if (url.endsWith('/incidents/incident-1')) return json(incident)
      return json({ detail: 'Not found' }, 404)
    }))

    render(
      <MemoryRouter initialEntries={['/handoffs/handoff-1']}>
        <Routes>
          <Route path="/handoffs/:handoffId" element={
            <AuthProvider><HandoffPage /></AuthProvider>
          } />
        </Routes>
      </MemoryRouter>,
    )

    expect(await screen.findByLabelText('Optional acceptance note')).toHaveAttribute('maxLength', '4000')
    const returnReason = screen.getByLabelText('Return with a reason')
    expect(returnReason).toHaveAttribute('maxLength', '4000')
    fireEvent.change(returnReason, { target: { value: '   ' } })
    fireEvent.submit(returnReason.closest('form')!)
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(await screen.findByRole('alert')).toHaveTextContent('A return reason must not be blank.')
  })

  it('rejects user provisioning values outside backend validation', async () => {
    const user = userEvent.setup()
    const calls: { url: string; method?: string }[] = []
    vi.stubGlobal('fetch', vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input)
      calls.push({ url, method: init?.method })
      if (url.endsWith('/auth/me')) return json(authenticatedUser)
      if (url.endsWith('/auth/csrf')) {
        return json({ headerName: 'X-CSRF-TOKEN', token: 'csrf-value' })
      }
      if (new URL(url, 'http://localhost').pathname.endsWith('/users')) {
        return json(userPage(0))
      }
      return json({ detail: 'Not found' }, 404)
    }))

    render(
      <MemoryRouter>
        <AuthProvider><UsersPage /></AuthProvider>
      </MemoryRouter>,
    )

    await screen.findByRole('heading', { name: 'Team access' })
    await user.type(screen.getByLabelText('Full name'), 'New user')
    await user.type(screen.getByLabelText('Email'), 'new@example.test')
    await user.type(screen.getByLabelText(/Temporary password/), '€'.repeat(25))
    await user.click(screen.getByRole('button', { name: 'Create account' }))

    expect(calls.some(({ url, method }) => url.endsWith('/users') && method === 'POST')).toBe(false)
    expect(await screen.findByRole('alert')).toHaveTextContent('no more than 72 UTF-8 bytes')

    fireEvent.change(screen.getByLabelText('Full name'), { target: { value: '   ' } })
    fireEvent.change(screen.getByLabelText(/Temporary password/), { target: { value: 'valid-password' } })
    fireEvent.submit(screen.getByLabelText('Full name').closest('form')!)
    expect(calls.some(({ url, method }) => url.endsWith('/users') && method === 'POST')).toBe(false)
    expect(await screen.findByRole('alert')).toHaveTextContent('Full name must not be blank.')
  })

  it('updates current auth privileges after self-demotion and blocks admin routes', async () => {
    const user = userEvent.setup()
    let currentRole: 'ADMIN' | 'ENGINEER' = 'ADMIN'
    let userListRequests = 0
    let auditRequests = 0
    const admin = { ...authenticatedUser, fullName: 'Admin One', role: 'ADMIN' as const }

    window.history.replaceState({}, '', '/users')
    vi.stubGlobal('fetch', vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input)
      const method = init?.method ?? 'GET'
      const requestUrl = new URL(url, 'http://localhost')

      if (url.endsWith('/auth/me')) return json({ ...admin, role: currentRole })
      if (url.endsWith('/auth/csrf')) {
        return json({ headerName: 'X-CSRF-TOKEN', token: 'csrf-value' })
      }
      if (requestUrl.pathname.endsWith('/users') && method === 'GET') {
        userListRequests += 1
        const page = userPage(0)
        return json({
          ...page,
          content: [{
            ...page.content[0],
            id: admin.id,
            fullName: admin.fullName,
            email: admin.email,
            role: currentRole,
          }],
        })
      }
      if (requestUrl.pathname.endsWith(`/users/${admin.id}`) && method === 'PATCH') {
        currentRole = 'ENGINEER'
        return json({
          id: admin.id,
          fullName: admin.fullName,
          email: admin.email,
          role: currentRole,
          active: true,
          mustChangePassword: false,
          createdAt: '2026-01-01T10:00:00Z',
        })
      }
      if (requestUrl.pathname.endsWith('/dashboard')) {
        return json({
          openIncidents: 0,
          investigatingIncidents: 0,
          recentlyUpdatedIncidents: [],
          pendingHandoffs: [],
        })
      }
      if (requestUrl.pathname.endsWith('/admin/audit-events')) {
        auditRequests += 1
        return json({ detail: 'Administrator permission required' }, 403)
      }
      return json({ detail: 'Not found' }, 404)
    }))

    render(<App />)
    const roleSelect = await screen.findByRole('combobox', { name: 'Role for Admin One' })
    await user.selectOptions(roleSelect, 'ENGINEER')

    expect(await screen.findByRole('heading', { name: 'Overview' })).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Team access' })).not.toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Audit trail' })).not.toBeInTheDocument()
    expect(userListRequests).toBe(1)

    window.history.pushState({}, '', '/audit')
    window.dispatchEvent(new PopStateEvent('popstate'))
    await waitFor(() => expect(window.location.pathname).toBe('/'))
    expect(auditRequests).toBe(0)
  })
})

const authenticatedUser = {
  id: 'user-1',
  teamId: 'team-1',
  fullName: 'Engineer One',
  email: 'engineer@example.test',
  role: 'ENGINEER' as const,
  mustChangePassword: false,
}

const incident = {
  id: 'incident-1',
  title: 'Queue latency',
  description: 'Queue processing slowed.',
  severity: 'HIGH',
  status: 'INVESTIGATING',
  createdBy: 'user-1',
  createdAt: '2026-01-01T10:00:00Z',
  updatedAt: '2026-01-01T10:00:00Z',
}

function incidentPage(title: string) {
  return {
    content: [{ ...incident, title }],
    totalElements: 1,
    totalPages: 1,
    number: 0,
    size: 20,
  }
}

const evidence = {
  id: 'evidence-1',
  incidentId: 'incident-1',
  originalFilename: 'capture.txt',
  detectedContentType: 'text/plain',
  sizeBytes: 18,
  uploadedBy: 'user-1',
  createdAt: '2026-01-01T10:00:00Z',
}

function userPage(page: number) {
  return {
    content: [{
      id: `user-${page}`,
      fullName: `Member ${page}`,
      email: `member-${page}@example.test`,
      role: 'ENGINEER',
      active: true,
      mustChangePassword: false,
      createdAt: '2026-01-01T10:00:00Z',
    }],
    totalElements: 3,
    totalPages: 3,
    number: page,
    size: 50,
  }
}

function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}
