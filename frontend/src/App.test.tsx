import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { expect, test } from 'vitest'
import {
  fakeBackend,
  json,
  noContent,
  problem,
  renderApp,
  supervisor,
  technician,
} from './testBackend.tsx'

const notLoggedIn = problem(401, 'NOT_LOGGED_IN', 'Log in first.')

const usedSet = {
  barcode: 'SET-1',
  name: 'Basic set',
  state: 'IN_USE',
  version: 4,
  rounds: [],
}

test('logs in and shows the page that was asked for', async () => {
  const answers: Parameters<typeof fakeBackend>[0] = {
    'GET /api/auth/me': notLoggedIn,
    'POST /api/auth/login': () => {
      answers['GET /api/auth/me'] = technician
      return noContent()
    },
    'GET /api/sets': json([usedSet]),
  }
  fakeBackend(answers)
  renderApp('/sets')

  await userEvent.type(await screen.findByLabelText('Username'), 'tech')
  await userEvent.type(screen.getByLabelText('Password'), 'secret{Enter}')

  expect(await screen.findByRole('link', { name: 'SET-1' })).toBeDefined()
})

test('shows a wrong password', async () => {
  fakeBackend({
    'GET /api/auth/me': notLoggedIn,
    'POST /api/auth/login': problem(401, 'LOGIN_FAILED', 'Wrong username or password.'),
  })
  renderApp('/')

  await userEvent.type(await screen.findByLabelText('Username'), 'tech')
  await userEvent.type(screen.getByLabelText('Password'), 'wrong{Enter}')

  expect((await screen.findByRole('alert')).textContent).toBe('Wrong username or password.')
})

test('logs out and hides all data', async () => {
  const answers: Parameters<typeof fakeBackend>[0] = {
    'GET /api/auth/me': technician,
    'GET /api/sets': json([usedSet]),
    'POST /api/auth/logout': () => {
      answers['GET /api/auth/me'] = notLoggedIn
      return noContent()
    },
  }
  fakeBackend(answers)
  renderApp('/sets')

  await screen.findByRole('link', { name: 'SET-1' })
  await userEvent.click(screen.getByRole('button', { name: 'Log out' }))

  expect(await screen.findByRole('heading', { name: 'Log in' })).toBeDefined()
  expect(screen.queryByText('SET-1')).toBeNull()
  expect(screen.queryByText(/session has ended/)).toBeNull()
})

test('explains why the login page appears when the session has ended', async () => {
  fakeBackend({ 'GET /api/auth/me': technician, 'GET /api/sets': notLoggedIn })
  renderApp('/sets')

  expect(await screen.findByText(/session has ended/)).toBeDefined()
})

test('only a supervisor can see the form to register a set', async () => {
  fakeBackend({ 'GET /api/auth/me': supervisor, 'GET /api/sets': json([usedSet]) })
  renderApp('/sets')
  await screen.findByRole('link', { name: 'SET-1' })
  expect(screen.getByRole('button', { name: 'Register set' })).toBeDefined()
})

test('a technician cannot see the form to register a set', async () => {
  fakeBackend({ 'GET /api/auth/me': technician, 'GET /api/sets': json([usedSet]) })
  renderApp('/sets')
  await screen.findByRole('link', { name: 'SET-1' })
  expect(screen.queryByRole('button', { name: 'Register set' })).toBeNull()
})

test('marks the field that is not valid', async () => {
  fakeBackend({
    'GET /api/auth/me': supervisor,
    'GET /api/sets': json([]),
    'POST /api/sets': problem(400, 'BAD_REQUEST', 'Invalid', { barcode: 'must be shorter' }),
  })
  renderApp('/sets')

  const barcode = await screen.findByLabelText('Barcode')
  await userEvent.type(barcode, 'set 1')
  await userEvent.type(screen.getByLabelText('Name'), 'Basic set{Enter}')

  expect(await screen.findByText('must be shorter')).toBeDefined()
  expect(barcode.getAttribute('aria-invalid')).toBe('true')
})

test('explains a version conflict and shows the latest data', async () => {
  const answers: Parameters<typeof fakeBackend>[0] = {
    'GET /api/auth/me': technician,
    'GET /api/sets/SET-1': json(usedSet),
    'GET /api/sets/SET-1/history': json([]),
    'POST /api/sets/SET-1/state': () => {
      answers['GET /api/sets/SET-1'] = json({ ...usedSet, state: 'DECONTAMINATION', version: 5 })
      return problem(409, 'STALE_VERSION', 'Reload.')()
    },
  }
  fakeBackend(answers)
  renderApp('/sets/SET-1')

  await userEvent.click(await screen.findByRole('button', { name: /Return after use/ }))

  // The other person has already returned the set, so the button is gone but not the message.
  expect(await screen.findByText(/Scan this set into a/)).toBeDefined()
  expect(screen.queryByRole('button', { name: /Return after use/ })).toBeNull()
  expect(screen.getByRole('alert').textContent).toMatch(/Someone else changed this/)
})

test('warns that a change may be lost when the connection breaks', async () => {
  fakeBackend({
    'GET /api/auth/me': technician,
    'GET /api/sets/SET-1': json(usedSet),
    'GET /api/sets/SET-1/history': json([]),
    'POST /api/sets/SET-1/state': () => {
      throw new TypeError('Failed to fetch')
    },
  })
  renderApp('/sets/SET-1')

  await userEvent.click(await screen.findByRole('button', { name: /Return after use/ }))

  expect((await screen.findByRole('alert')).textContent).toMatch(/may not have been saved/)
})

test('a failed scan stays visible after the next good scan', async () => {
  const load = { id: 7, machineId: 'WD-1', status: 'OPEN', startedAt: null, version: 0, sets: [] }
  const refused = problem(404, 'SET_NOT_FOUND', 'No set has this barcode.')
  const answers: Parameters<typeof fakeBackend>[0] = {
    'GET /api/auth/me': technician,
    'GET /api/washer-loads/7': json(load),
    'POST /api/washer-loads/7/sets': refused,
  }
  const fetchMock = fakeBackend(answers)
  renderApp('/washer-loads/7')

  await userEvent.type(await screen.findByLabelText('Set barcode'), 'set-9{Enter}set-9{Enter}')
  await screen.findByRole('alert')
  answers['POST /api/washer-loads/7/sets'] = json(load)
  answers['GET /api/washer-loads/7'] = json({
    ...load,
    sets: [{ barcode: 'SET-1', name: 'Basic set', state: 'DECONTAMINATION' }],
  })
  // Like a scanner: the field is still focused and gets text and Enter.
  await userEvent.keyboard('set-1{Enter}')

  expect(await screen.findByRole('link', { name: 'SET-1' })).toBeDefined()
  expect(within(screen.getByRole('alert')).getByText(/SET-9: No set has this barcode/)).toBeDefined()
  expect(fetchMock).toHaveBeenCalledWith(
    '/api/washer-loads/7/sets',
    expect.objectContaining({ body: '{"barcode":"SET-1"}' }),
  )
})

test('shows unmatched records with readable results and fault codes', async () => {
  const record = {
    cycleId: 'WD-1-1767225600-1',
    machineId: 'WD-1',
    cycleStartedAt: '2026-01-01T00:00:00Z',
    result: 'FAIL',
    faultCode: 'DOOR_OPENED',
    receivedAt: '2026-01-01T00:03:21Z',
  }
  fakeBackend({
    'GET /api/auth/me': technician,
    'GET /api/machines': json([]),
    'GET /api/washer-loads': json([]),
    'GET /api/cycle-records/unmatched': json([
      record,
      { ...record, cycleId: 'WD-1-1767225600-2', faultCode: 'NEW_CODE' },
    ]),
  })
  renderApp('/washer-loads')

  const known = (await screen.findByText('WD-1-1767225600-1')).closest('tr')!
  expect(within(known).getByText('Failed')).toBeDefined()
  expect(within(known).getByText('Door opened')).toBeDefined()
  expect(screen.getByText('NEW_CODE')).toBeDefined()
})

test('lists the sets that can be issued and warns about a pending indicator', async () => {
  const stored = (barcode: string, sterilizerLoadId: number) => ({
    barcode,
    name: 'Basic set',
    state: 'STORAGE',
    version: 1,
    rounds: [{ number: 1, sterilizerLoadId }],
  })
  const load = { machineId: 'ST-1', status: 'PASSED', recalledAt: null }
  fakeBackend({
    'GET /api/auth/me': technician,
    'GET /api/sets': json([stored('SET-1', 1), stored('SET-2', 2), { ...usedSet, barcode: 'SET-3' }]),
    'GET /api/sets/SET-1': json(stored('SET-1', 1)),
    'GET /api/sets/SET-2': json(stored('SET-2', 2)),
    'GET /api/sterilizer-loads': json([
      { ...load, id: 1, indicatorResult: 'PASS' },
      { ...load, id: 2, indicatorResult: 'PENDING' },
    ]),
  })
  renderApp('/issue')

  const warning = await screen.findByText('Warning: load 2 can still be recalled.')
  expect(within(warning.closest('tr')!).getByRole('link', { name: 'SET-2' })).toBeDefined()
  const passed = screen.getByRole('link', { name: 'SET-1' }).closest('tr')!
  expect(passed.textContent).toBe('SET-1Basic setPassed')
  expect(screen.queryByText('SET-3')).toBeNull()
})
