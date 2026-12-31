import { fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { describe, expect, it, vi } from 'vitest'
import { AuthProvider } from './auth'
import { IncidentDetailPage } from './pages'

describe('incident investigation form', () => {
  it('requires an outcome before an ATTEMPT can be submitted', async () => {
    const calls: { url: string; method?: string }[] = []
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input)
      calls.push({ url, method: init?.method })
      if (url.endsWith('/auth/csrf')) {
        return json({ headerName: 'X-CSRF-TOKEN', token: 'csrf-value' })
      }
      if (url.endsWith('/auth/me')) {
        return json({
          id: 'user-1',
          teamId: 'team-1',
          fullName: 'Engineer One',
          email: 'engineer@example.test',
          role: 'ENGINEER',
          mustChangePassword: false,
        })
      }
      if (url.endsWith('/incidents/incident-1')) {
        return json({
          id: 'incident-1',
          title: 'Queue latency',
          description: 'Queue processing slowed.',
          severity: 'HIGH',
          status: 'INVESTIGATING',
          createdBy: 'user-1',
          createdAt: '2026-01-01T10:00:00Z',
          updatedAt: '2026-01-01T10:00:00Z',
        })
      }
      if (url.endsWith('/investigation-entries')
        || url.endsWith('/evidence')
        || url.endsWith('/handoffs')
        || url.endsWith('/timeline')
        || url.endsWith('/team-members')) {
        return json([])
      }
      return json({ detail: 'Not found' }, 404)
    })
    vi.stubGlobal('fetch', fetchMock)

    render(
      <MemoryRouter initialEntries={['/incidents/incident-1']}>
        <Routes>
          <Route path="/incidents/:incidentId" element={
            <AuthProvider><IncidentDetailPage /></AuthProvider>
          } />
        </Routes>
      </MemoryRouter>,
    )

    await screen.findByRole('heading', { name: 'Queue latency' })
    expect(screen.getByLabelText('Description')).toHaveAttribute('maxLength', '20000')
    expect(screen.getByLabelText('What did you learn or do?')).toHaveAttribute('maxLength', '20000')
    fireEvent.change(screen.getByLabelText('Entry type'), {
      target: { value: 'ATTEMPT' },
    })
    const outcome = screen.getByLabelText('Outcome')
    expect(outcome).toBeRequired()
    expect(outcome).toHaveAttribute('maxLength', '20000')

    fireEvent.click(screen.getByRole('button', { name: 'Add entry' }))
    expect(calls.some(({ url, method }) =>
      url.endsWith('/investigation-entries')
        && method === 'POST',
    )).toBe(false)

    fireEvent.change(screen.getByLabelText('What did you learn or do?'), {
      target: { value: 'Attempted a restart.' },
    })
    fireEvent.change(outcome, { target: { value: '   ' } })
    fireEvent.submit(screen.getByLabelText('What did you learn or do?').closest('form')!)
    expect(calls.some(({ url, method }) =>
      url.endsWith('/investigation-entries') && method === 'POST',
    )).toBe(false)
    expect(await screen.findByRole('alert')).toHaveTextContent('Investigation content and attempt outcome must not be blank.')

    const description = screen.getByLabelText('Description')
    fireEvent.change(description, { target: { value: '   ' } })
    fireEvent.submit(description.closest('form')!)
    expect(calls.some(({ url, method }) =>
      url.endsWith('/incidents/incident-1') && method === 'PATCH',
    )).toBe(false)
    expect(screen.getByRole('button', { name: 'Save incident' })).not.toBeDisabled()
    expect(await screen.findByRole('alert')).toHaveTextContent('Incident title and description must not be blank.')
  })

  it('does not submit whitespace-only investigation content', async () => {
    const calls: { url: string; method?: string }[] = []
    vi.stubGlobal('fetch', vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input)
      calls.push({ url, method: init?.method })
      if (url.endsWith('/auth/csrf')) {
        return json({ headerName: 'X-CSRF-TOKEN', token: 'csrf-value' })
      }
      if (url.endsWith('/auth/me')) {
        return json({
          id: 'user-1',
          teamId: 'team-1',
          fullName: 'Engineer One',
          email: 'engineer@example.test',
          role: 'ENGINEER',
          mustChangePassword: false,
        })
      }
      if (url.endsWith('/incidents/incident-1')) {
        return json({
          id: 'incident-1',
          title: 'Queue latency',
          description: 'Queue processing slowed.',
          severity: 'HIGH',
          status: 'INVESTIGATING',
          createdBy: 'user-1',
          createdAt: '2026-01-01T10:00:00Z',
          updatedAt: '2026-01-01T10:00:00Z',
        })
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
            <AuthProvider><IncidentDetailPage /></AuthProvider>
          } />
        </Routes>
      </MemoryRouter>,
    )

    await screen.findByRole('heading', { name: 'Queue latency' })
    fireEvent.change(screen.getByLabelText('What did you learn or do?'), {
      target: { value: '   ' },
    })
    fireEvent.submit(screen.getByLabelText('What did you learn or do?').closest('form')!)

    expect(calls.some(({ url, method }) =>
      url.endsWith('/investigation-entries') && method === 'POST',
    )).toBe(false)
    expect(await screen.findByRole('alert')).toHaveTextContent('Investigation content must not be blank.')
  })
})

function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}
