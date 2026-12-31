/** The backend refused the request. `code` is one of the codes in docs/api.md. */
export class ApiError extends Error {
  readonly status: number
  readonly code: string
  readonly fieldErrors: Record<string, string>

  constructor(problem: Problem) {
    super(problem.detail)
    this.status = problem.status
    this.code = problem.code
    this.fieldErrors = problem.errors ?? {}
  }
}

/** No answer from the backend, so it is unknown whether a change was saved. */
export class ConnectionError extends Error {}

interface Problem {
  status: number
  code: string
  detail: string
  errors?: Record<string, string>
}

const TIMEOUT_MS = 15_000

export function get<T>(path: string): Promise<T> {
  return send<T>(path, {})
}

export function post<T>(path: string, body?: object): Promise<T> {
  return change<T>(path, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  })
}

export function remove<T>(path: string): Promise<T> {
  return change<T>(path, { method: 'DELETE' })
}

export function logIn(username: string, password: string): Promise<void> {
  return change('/api/auth/login', {
    method: 'POST',
    body: new URLSearchParams({ username, password }),
  })
}

async function change<T>(path: string, init: RequestInit): Promise<T> {
  if (!csrfToken()) {
    // Any answer sets the cookie, even a 401.
    await request('/api/auth/me', {})
  }
  // Read for every request, because login changes the token.
  const headers = { ...init.headers, 'X-XSRF-TOKEN': csrfToken() ?? '' }
  return send<T>(path, { ...init, headers })
}

async function send<T>(path: string, init: RequestInit): Promise<T> {
  const response = await request(path, init)
  if (!response.ok) {
    throw await toError(response)
  }
  return (response.status === 204 ? undefined : await response.json()) as T
}

async function request(path: string, init: RequestInit): Promise<Response> {
  try {
    return await fetch(path, { ...init, signal: AbortSignal.timeout(TIMEOUT_MS) })
  } catch {
    throw new ConnectionError('No connection to the server.')
  }
}

async function toError(response: Response): Promise<Error> {
  const type = response.headers.get('Content-Type') ?? ''
  if (!type.includes('application/problem+json')) {
    // The backend always sends a problem detail. This came from a proxy in front of it.
    return new ConnectionError('No connection to the server.')
  }
  return new ApiError((await response.json()) as Problem)
}

function csrfToken(): string | undefined {
  return document.cookie
    .split('; ')
    .find((cookie) => cookie.startsWith('XSRF-TOKEN='))
    ?.slice('XSRF-TOKEN='.length)
}
