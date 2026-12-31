import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { AuthProvider } from './auth'
import { ChangePasswordPage, IncidentsPage, LoginPage } from './pages'

describe('login screen', () => {
  beforeEach(() => {
    vi.stubGlobal('fetch', vi.fn(async (input: RequestInfo | URL) => {
      const url = String(input)
      if (url.endsWith('/auth/csrf')) {
        return new Response(JSON.stringify({
          headerName: 'X-CSRF-TOKEN',
          token: 'csrf-value',
        }), { status: 200, headers: { 'Content-Type': 'application/json' } })
      }
      if (url.endsWith('/auth/login')) {
        return new Response(JSON.stringify({ detail: 'Invalid email or password' }), {
          status: 401,
          headers: { 'Content-Type': 'application/problem+json' },
        })
      }
      return new Response(JSON.stringify({ detail: 'Authentication required' }), {
        status: 401,
        headers: { 'Content-Type': 'application/problem+json' },
      })
    }))
  })

  it('requires an email and password before submission', async () => {
    render(
      <MemoryRouter>
        <AuthProvider><LoginPage /></AuthProvider>
      </MemoryRouter>,
    )
    const email = screen.getByLabelText('Work email')
    const password = screen.getByLabelText('Password')
    expect(email).toBeRequired()
    expect(password).toBeRequired()
    expect(email).toHaveAttribute('type', 'email')
    expect(password).toHaveAttribute('type', 'password')
    expect(email).toHaveAttribute('maxLength', '255')
    expect(password).toHaveAttribute('maxLength', '72')
  })

  it('shows the server authentication error without revealing account details', async () => {
    render(
      <MemoryRouter>
        <AuthProvider><LoginPage /></AuthProvider>
      </MemoryRouter>,
    )
    fireEvent.change(screen.getByLabelText('Work email'), {
      target: { value: 'user@example.test' },
    })
    fireEvent.change(screen.getByLabelText('Password'), {
      target: { value: 'bad-password' },
    })
    fireEvent.click(screen.getByRole('button', { name: 'Sign in' }))

    await waitFor(() => {
      expect(screen.getByRole('alert')).toHaveTextContent('Invalid email or password')
    })
  })

  it('rejects a whitespace-only password before calling the login endpoint', async () => {
    const calls: { url: string; method?: string }[] = []
    vi.stubGlobal('fetch', vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input)
      calls.push({ url, method: init?.method })
      if (url.endsWith('/auth/csrf')) {
        return new Response(JSON.stringify({ headerName: 'X-CSRF-TOKEN', token: 'csrf-value' }), {
          status: 200,
          headers: { 'Content-Type': 'application/json' },
        })
      }
      if (url.endsWith('/auth/me')) {
        return new Response(JSON.stringify({ detail: 'Authentication required' }), {
          status: 401,
          headers: { 'Content-Type': 'application/problem+json' },
        })
      }
      return new Response(JSON.stringify({ detail: 'Not found' }), {
        status: 404,
        headers: { 'Content-Type': 'application/problem+json' },
      })
    }))

    render(
      <MemoryRouter>
        <AuthProvider><LoginPage /></AuthProvider>
      </MemoryRouter>,
    )
    fireEvent.change(screen.getByLabelText('Work email'), { target: { value: 'user@example.test' } })
    fireEvent.change(screen.getByLabelText('Password'), { target: { value: '   ' } })
    fireEvent.submit(screen.getByLabelText('Password').closest('form')!)

    expect(calls.some(({ url }) => url.endsWith('/auth/login'))).toBe(false)
    expect(await screen.findByRole('alert')).toHaveTextContent('Password must not be blank.')

    fireEvent.change(screen.getByLabelText('Password'), { target: { value: '€'.repeat(25) } })
    fireEvent.submit(screen.getByLabelText('Password').closest('form')!)
    expect(calls.some(({ url }) => url.endsWith('/auth/login'))).toBe(false)
    expect(await screen.findByRole('alert')).toHaveTextContent('Password must be no more than 72 UTF-8 bytes.')
  })

  it('matches backend incident search and description length limits', async () => {
    vi.stubGlobal('fetch', vi.fn(async (input: RequestInfo | URL) => {
      const url = String(input)
      if (url.includes('/incidents?')) {
        return new Response(JSON.stringify({
          content: [],
          totalElements: 0,
          totalPages: 0,
          number: 0,
          size: 20,
        }), { status: 200, headers: { 'Content-Type': 'application/json' } })
      }
      return new Response(JSON.stringify({ detail: 'Not found' }), {
        status: 404,
        headers: { 'Content-Type': 'application/problem+json' },
      })
    }))

    render(<MemoryRouter><IncidentsPage /></MemoryRouter>)

    expect(screen.getByRole('textbox', { name: 'Search incidents' })).toHaveAttribute('maxLength', '100')
    expect(screen.getByRole('textbox', { name: 'Description' })).toHaveAttribute('maxLength', '20000')
  })

  it('matches password-change limits and rejects an overlong UTF-8 current password', async () => {
    const calls: { url: string; method?: string }[] = []
    vi.stubGlobal('fetch', vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input)
      calls.push({ url, method: init?.method })
      if (url.endsWith('/auth/me')) {
        return new Response(JSON.stringify({
          id: 'user-1',
          teamId: 'team-1',
          fullName: 'Engineer One',
          email: 'engineer@example.test',
          role: 'ENGINEER',
          mustChangePassword: true,
        }), { status: 200, headers: { 'Content-Type': 'application/json' } })
      }
      if (url.endsWith('/auth/csrf')) {
        return new Response(JSON.stringify({ headerName: 'X-CSRF-TOKEN', token: 'csrf-value' }), {
          status: 200,
          headers: { 'Content-Type': 'application/json' },
        })
      }
      return new Response(JSON.stringify({ detail: 'Not found' }), {
        status: 404,
        headers: { 'Content-Type': 'application/problem+json' },
      })
    }))

    render(
      <MemoryRouter>
        <AuthProvider><ChangePasswordPage /></AuthProvider>
      </MemoryRouter>,
    )
    const currentPassword = screen.getByLabelText('Temporary password')
    expect(currentPassword).toHaveAttribute('maxLength', '72')
    expect(screen.getByLabelText('New password')).toHaveAttribute('maxLength', '72')
    expect(screen.getByLabelText('New password')).toHaveAttribute('minLength', '12')

    fireEvent.change(currentPassword, { target: { value: '€'.repeat(25) } })
    fireEvent.change(screen.getByLabelText('New password'), { target: { value: 'new-password-1' } })
    fireEvent.change(screen.getByLabelText('Confirm new password'), { target: { value: 'new-password-1' } })
    fireEvent.submit(currentPassword.closest('form')!)

    expect(calls.some(({ url }) => url.endsWith('/auth/password'))).toBe(false)
    expect(await screen.findByRole('alert')).toHaveTextContent('Current password must be no more than 72 UTF-8 bytes.')
  })

  it('rejects whitespace-only incident fields before creating an incident', async () => {
    const calls: { url: string; method?: string }[] = []
    vi.stubGlobal('fetch', vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input)
      calls.push({ url, method: init?.method })
      if (url.includes('/incidents?')) {
        return new Response(JSON.stringify({
          content: [],
          totalElements: 0,
          totalPages: 0,
          number: 0,
          size: 20,
        }), { status: 200, headers: { 'Content-Type': 'application/json' } })
      }
      return new Response(JSON.stringify({ detail: 'Not found' }), {
        status: 404,
        headers: { 'Content-Type': 'application/problem+json' },
      })
    }))

    render(<MemoryRouter><IncidentsPage /></MemoryRouter>)
    fireEvent.change(screen.getByLabelText('Title'), { target: { value: '   ' } })
    fireEvent.change(screen.getByLabelText('Description'), { target: { value: 'Valid text' } })
    fireEvent.submit(screen.getByLabelText('Title').closest('form')!)

    expect(calls.some(({ url, method }) => url.endsWith('/incidents') && method === 'POST')).toBe(false)
    expect(screen.getByText('Title must not be blank.')).toBeInTheDocument()
  })
})
