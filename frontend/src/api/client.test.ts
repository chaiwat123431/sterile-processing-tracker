import { expect, test, vi } from 'vitest'
import { fakeBackend, json, problem } from '../testBackend.tsx'
import { ApiError, ConnectionError, get, post } from './client.ts'

function headersOfLastRequest(fetchMock: ReturnType<typeof fakeBackend>) {
  return new Headers(fetchMock.mock.lastCall?.[1]?.headers)
}

test('sends the CSRF token from the cookie with every change', async () => {
  const fetchMock = fakeBackend({ 'POST /api/sets': json({}) })

  await post('/api/sets', {})
  expect(headersOfLastRequest(fetchMock).get('X-XSRF-TOKEN')).toBe('token-1')

  document.cookie = 'XSRF-TOKEN=token-2'
  await post('/api/sets', {})
  expect(headersOfLastRequest(fetchMock).get('X-XSRF-TOKEN')).toBe('token-2')
})

test('gets a CSRF token first when there is none', async () => {
  const fetchMock = fakeBackend({
    'GET /api/auth/me': () => {
      document.cookie = 'XSRF-TOKEN=fresh'
      return problem(401, 'NOT_LOGGED_IN', 'Log in first.')()
    },
    'POST /api/sets': json({}),
  })
  document.cookie = 'XSRF-TOKEN=; Max-Age=0'

  await post('/api/sets', {})

  expect(headersOfLastRequest(fetchMock).get('X-XSRF-TOKEN')).toBe('fresh')
})

test('keeps the code and the field messages of a refused request', async () => {
  fakeBackend({
    'POST /api/sets': problem(400, 'BAD_REQUEST', 'Invalid', { barcode: 'must not be null' }),
  })

  const error = await post('/api/sets', {}).catch((reason: unknown) => reason)

  expect(error).toBeInstanceOf(ApiError)
  expect(error).toMatchObject({
    code: 'BAD_REQUEST',
    fieldErrors: { barcode: 'must not be null' },
  })
})

test('reports a lost connection, also when a proxy answers for the backend', async () => {
  fakeBackend({ 'GET /api/sets': () => new Response('', { status: 500 }) })
  await expect(get('/api/sets')).rejects.toBeInstanceOf(ConnectionError)

  vi.stubGlobal('fetch', () => Promise.reject(new TypeError('Failed to fetch')))
  await expect(get('/api/sets')).rejects.toBeInstanceOf(ConnectionError)
})
