import { beforeEach, describe, expect, it, vi } from 'vitest'
import { apiRequest, resetApiStateForTests } from './api'

describe('session API client', () => {
  beforeEach(() => {
    resetApiStateForTests()
    vi.stubGlobal('fetch', vi.fn())
  })

  it('obtains and sends the session CSRF token for a state-changing request', async () => {
    const fetchMock = vi.mocked(fetch)
    fetchMock
      .mockResolvedValueOnce(new Response(JSON.stringify({
        headerName: 'X-CSRF-TOKEN',
        token: 'csrf-value',
      }), { status: 200, headers: { 'Content-Type': 'application/json' } }))
      .mockResolvedValueOnce(new Response(null, { status: 204 }))

    await apiRequest<void>('/auth/logout', { method: 'POST' })

    expect(fetchMock).toHaveBeenNthCalledWith(
      1,
      '/api/v1/auth/csrf',
      expect.objectContaining({ credentials: 'include' }),
    )
    const request = fetchMock.mock.calls[1]
    const init = request[1] as RequestInit
    expect(new Headers(init.headers).get('X-CSRF-TOKEN')).toBe('csrf-value')
    expect(init.credentials).toBe('include')
  })

  it('surfaces server validation detail without replacing it with a generic success shape', async () => {
    const fetchMock = vi.mocked(fetch)
    fetchMock
      .mockResolvedValueOnce(new Response(JSON.stringify({
        headerName: 'X-CSRF-TOKEN',
        token: 'csrf-value',
      }), { status: 200, headers: { 'Content-Type': 'application/json' } }))
      .mockResolvedValueOnce(new Response(JSON.stringify({
        detail: 'An account with this email already exists',
      }), { status: 409, headers: { 'Content-Type': 'application/problem+json' } }))

    await expect(apiRequest('/users', {
      method: 'POST',
      body: JSON.stringify({ email: 'duplicate@example.test' }),
    })).rejects.toMatchObject({
      message: 'An account with this email already exists',
      status: 409,
    })
  })
})
