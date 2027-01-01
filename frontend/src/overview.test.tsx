import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { expect, test } from 'vitest'
import { fakeBackend, json, noContent, problem, renderApp, technician } from './testBackend.tsx'

const inspected = (barcode: string, inspectionResult: string | null) => ({
  barcode,
  name: 'Basic set',
  state: 'INSPECTION',
  version: 1,
  rounds: [{ number: 1, inspectionResult }],
})

const load = (id: number, indicatorResult: string, recalledAt: string | null = null) => ({
  id,
  machineId: 'ST-1',
  status: 'PASSED',
  indicatorResult,
  recalledAt,
  startedAt: '2026-01-01T10:00:00Z',
  version: 4,
})

/** A recall of one set that was in round 1. */
const recallWithSetNowIn = (state: string, round: number) =>
  json({ sets: [{ barcode: 'SET-9', affectedRound: 1, now: { state, round } }] })

const nothing = {
  'GET /api/auth/me': technician,
  'GET /api/sets': json([]),
  'GET /api/sterilizer-loads': json([]),
  'GET /api/cycle-records/unmatched': json([]),
}

test('shows what needs attention and where the sets are', async () => {
  fakeBackend({
    ...nothing,
    'GET /api/sets': json([
      inspected('SET-1', null),
      inspected('SET-2', 'PASS'),
      { barcode: 'SET-3', name: 'Basic set', state: 'STORAGE', version: 1 },
    ]),
    'GET /api/sets/SET-1': json(inspected('SET-1', null)),
    'GET /api/sets/SET-2': json(inspected('SET-2', 'PASS')),
    'GET /api/sterilizer-loads': json([
      load(4, 'PENDING'),
      load(3, 'PENDING'),
      load(2, 'FAIL', '2026-01-02T08:00:00Z'),
      load(1, 'FAIL', '2026-01-02T08:00:00Z'),
    ]),
    'GET /api/sterilizer-loads/2/recall': recallWithSetNowIn('QUARANTINE', 1),
    'GET /api/sterilizer-loads/1/recall': recallWithSetNowIn('STORAGE', 2),
  })
  renderApp('/')

  const tasks = within(await screen.findByRole('region', { name: 'Needs attention' }))
  expect(await tasks.findByText('2 loads are waiting for an indicator result')).toBeDefined()
  expect(await tasks.findByText('1 set has to be inspected')).toBeDefined()
  expect(
    await tasks.findByText('1 recall has sets that are still in use or in quarantine'),
  ).toBeDefined()
  expect(tasks.queryByText(/cycle record/)).toBeNull()
  // The most urgent comes first.
  expect(tasks.getAllByRole('listitem').map((item) => item.textContent)).toEqual([
    expect.stringContaining('1 recall'),
    expect.stringContaining('2 loads'),
    expect.stringContaining('1 set'),
  ])

  const counts = within(screen.getByRole('list', { name: 'Number of sets' }))
  expect(counts.getAllByRole('listitem').map((item) => item.textContent)).toEqual([
    '0 Decontamination',
    '0 Washing',
    '2 Inspection',
    '0 Sterilization',
    '1 Storage',
    '0 In use',
    '0 Quarantine',
  ])
})

test('says when nothing needs attention', async () => {
  fakeBackend(nothing)
  renderApp('/overview')
  expect(await screen.findByText('Nothing needs attention right now.')).toBeDefined()
})

test('does not say that nothing needs attention when data is missing', async () => {
  fakeBackend({
    ...nothing,
    'GET /api/cycle-records/unmatched': problem(500, 'INTERNAL_ERROR', 'Something went wrong.'),
  })
  renderApp('/overview')
  expect((await screen.findByRole('alert')).textContent).toBe('Something went wrong.')
  expect(screen.queryByText(/Nothing needs attention/)).toBeNull()
})

test('a scanned barcode opens the set', async () => {
  const set = { ...inspected('SET-1', null), state: 'WASHING', rounds: [] }
  fakeBackend({
    ...nothing,
    'GET /api/sets/SET-1': json(set),
    'GET /api/sets/SET-1/history': json([]),
  })
  renderApp('/overview')
  await userEvent.type(await screen.findByLabelText('Find a set'), 'set-1{Enter}')
  expect(await screen.findByRole('heading', { name: 'Set SET-1' })).toBeDefined()
})

test('opens the overview for the next user after a logout', async () => {
  const answers: Parameters<typeof fakeBackend>[0] = {
    ...nothing,
    'POST /api/auth/logout': () => {
      answers['GET /api/auth/me'] = problem(401, 'NOT_LOGGED_IN', 'Log in first.')
      return noContent()
    },
    'POST /api/auth/login': () => {
      answers['GET /api/auth/me'] = technician
      return noContent()
    },
  }
  fakeBackend(answers)
  renderApp('/sets')

  await userEvent.click(await screen.findByRole('button', { name: 'Log out' }))
  await userEvent.type(await screen.findByLabelText('Username'), 'tech')
  await userEvent.type(screen.getByLabelText('Password'), 'secret{Enter}')
  expect(await screen.findByRole('heading', { name: 'Overview' })).toBeDefined()
})

test('counts only the cycle records that nobody has reviewed', async () => {
  const review = { reviewedAt: '2026-01-02T08:00:00Z', reviewedBy: 'super', reason: 'Test run' }
  const answers = {
    ...nothing,
    'GET /api/cycle-records/unmatched': json([{ review: null }, { review }]),
  }
  fakeBackend(answers)
  renderApp('/overview')

  expect(
    await screen.findByText('1 cycle record without a washer load has to be reviewed'),
  ).toBeDefined()
})

test('reviewed cycle records need no attention', async () => {
  const review = { reviewedAt: '2026-01-02T08:00:00Z', reviewedBy: 'super', reason: 'Test run' }
  fakeBackend({ ...nothing, 'GET /api/cycle-records/unmatched': json([{ review }]) })
  renderApp('/overview')

  expect(await screen.findByText('Nothing needs attention right now.')).toBeDefined()
})
