import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import App from './App'
import { resetApiStateForTests } from './api'

describe('browser authentication flow', () => {
  beforeEach(() => {
    resetApiStateForTests()
    window.history.replaceState({}, '', '/login')
  })

  it('authenticates, refreshes CSRF after login, and logs out of the protected workspace', async () => {
    const user = userEvent.setup()
    const calls: { url: string; init?: RequestInit }[] = []
    let authMeCalls = 0
    let csrfCalls = 0

    vi.stubGlobal('fetch', vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input)
      calls.push({ url, init })

      if (url.endsWith('/auth/me')) {
        authMeCalls += 1
        return authMeCalls === 1
          ? json({ detail: 'Authentication required' }, 401)
          : json(authenticatedUser)
      }
      if (url.endsWith('/auth/csrf')) {
        csrfCalls += 1
        return json({ headerName: 'X-CSRF-TOKEN', token: `csrf-${csrfCalls}` })
      }
      if (url.endsWith('/auth/login')) return json(authenticatedUser)
      if (url.endsWith('/auth/logout')) return new Response(null, { status: 204 })
      if (url.endsWith('/dashboard')) {
        return json({
          openIncidents: 0,
          investigatingIncidents: 0,
          recentlyUpdatedIncidents: [],
          pendingHandoffs: [],
        })
      }
      return json({ detail: 'Not found' }, 404)
    }))

    render(<App />)
    await user.type(screen.getByLabelText('Work email'), authenticatedUser.email)
    await user.type(screen.getByLabelText('Password'), 'synthetic-password')
    await user.click(screen.getByRole('button', { name: 'Sign in' }))

    expect(await screen.findByRole('heading', { name: 'Overview' })).toBeInTheDocument()

    const loginCall = calls.find((call) => call.url.endsWith('/auth/login'))
    expect(new Headers(loginCall?.init?.headers).get('X-CSRF-TOKEN')).toBe('csrf-1')
    expect(csrfCalls).toBe(2)

    await user.click(screen.getByRole('button', { name: 'Sign out' }))
    expect(await screen.findByRole('heading', { name: 'Welcome back' })).toBeInTheDocument()

    const logoutCall = calls.find((call) => call.url.endsWith('/auth/logout'))
    expect(new Headers(logoutCall?.init?.headers).get('X-CSRF-TOKEN')).toBe('csrf-2')
  })

  it('redirects unauthenticated users from protected routes to login', async () => {
    vi.stubGlobal('fetch', vi.fn(async (input: RequestInfo | URL) => {
      const url = String(input)
      if (url.endsWith('/auth/me')) {
        return json({ detail: 'Authentication required' }, 401)
      }
      return json({ detail: 'Not found' }, 404)
    }))
    window.history.replaceState({}, '', '/incidents')

    render(<App />)

    expect(await screen.findByRole('heading', { name: 'Welcome back' })).toBeInTheDocument()
  })

  it('clears the authenticated user when a protected API request returns 401', async () => {
    let incidentRequests = 0
    vi.stubGlobal('fetch', vi.fn(async (input: RequestInfo | URL) => {
      const url = String(input)
      if (url.endsWith('/auth/me')) return json(authenticatedUser)
      if (url.includes('/api/v1/incidents')) {
        incidentRequests += 1
        return json({ detail: 'Authentication required' }, 401)
      }
      return json({ detail: 'Not found' }, 404)
    }))
    window.history.replaceState({}, '', '/incidents')

    render(<App />)

    expect(await screen.findByRole('heading', { name: 'Welcome back' })).toBeInTheDocument()
    expect(incidentRequests).toBe(1)
  })

  it('clears the authenticated user when logout reports an expired session', async () => {
    const user = userEvent.setup()
    vi.stubGlobal('fetch', vi.fn(async (input: RequestInfo | URL) => {
      const url = String(input)
      if (url.endsWith('/auth/me')) return json(authenticatedUser)
      if (url.endsWith('/auth/csrf')) {
        return json({ headerName: 'X-CSRF-TOKEN', token: 'csrf-value' })
      }
      if (url.endsWith('/auth/logout')) {
        return json({ detail: 'Authentication required' }, 401)
      }
      if (url.endsWith('/dashboard')) {
        return json({
          openIncidents: 0,
          investigatingIncidents: 0,
          recentlyUpdatedIncidents: [],
          pendingHandoffs: [],
        })
      }
      return json({ detail: 'Not found' }, 404)
    }))
    window.history.replaceState({}, '', '/')

    render(<App />)
    expect(await screen.findByRole('heading', { name: 'Overview' })).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Sign out' }))
    expect(await screen.findByRole('heading', { name: 'Welcome back' })).toBeInTheDocument()
  })

  it.each([
    ['unauthenticated', json({ detail: 'Authentication required' }, 401)],
    ['an older authenticated session', json({ ...authenticatedUser, mustChangePassword: true })],
  ])('does not let an outdated initial session check override login (%s)', async (_scenario, staleResponse) => {
    const user = userEvent.setup()
    const calls: string[] = []
    let authMeCalls = 0
    let csrfCalls = 0
    let resolveInitialSession!: (response: Response) => void
    const initialSession = new Promise<Response>((resolve) => {
      resolveInitialSession = resolve
    })

    vi.stubGlobal('fetch', vi.fn(async (input: RequestInfo | URL) => {
      const url = String(input)
      calls.push(url)

      if (url.endsWith('/auth/me')) {
        authMeCalls += 1
        return authMeCalls === 1 ? initialSession : json(authenticatedUser)
      }
      if (url.endsWith('/auth/csrf')) {
        csrfCalls += 1
        return json({ headerName: 'X-CSRF-TOKEN', token: `csrf-${csrfCalls}` })
      }
      if (url.endsWith('/auth/login')) return json(authenticatedUser)
      if (url.endsWith('/dashboard')) {
        return json({
          openIncidents: 0,
          investigatingIncidents: 0,
          recentlyUpdatedIncidents: [],
          pendingHandoffs: [],
        })
      }
      return json({ detail: 'Not found' }, 404)
    }))

    render(<App />)
    await user.type(screen.getByLabelText('Work email'), authenticatedUser.email)
    await user.type(screen.getByLabelText('Password'), 'synthetic-password')
    await user.click(screen.getByRole('button', { name: 'Sign in' }))

    await waitFor(() => expect(authMeCalls).toBe(2))
    resolveInitialSession(staleResponse)

    expect(await screen.findByRole('heading', { name: 'Overview' })).toBeInTheDocument()
    expect(calls.some((url) => url.endsWith('/auth/login'))).toBe(true)
  })
})

const authenticatedUser = {
  id: 'user-1',
  teamId: 'team-1',
  fullName: 'Admin One',
  email: 'admin@example.test',
  role: 'ADMIN' as const,
  mustChangePassword: false,
}

function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}
