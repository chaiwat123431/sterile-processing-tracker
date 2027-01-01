import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { expect, test } from 'vitest'
import { fakeBackend, json, problem, renderApp, supervisor, technician } from './testBackend.tsx'

const record = {
  cycleId: 'WD-1-1767225600-1',
  machineId: 'WD-1',
  cycleStartedAt: '2026-01-01T00:00:00Z',
  result: 'FAIL',
  faultCode: 'DOOR_OPENED',
  receivedAt: '2026-01-01T00:03:21Z',
  review: null,
}

const reviewed = {
  ...record,
  review: { reviewedAt: '2026-01-02T08:00:00Z', reviewedBy: 'super', reason: 'Test run' },
}

const washingPage = {
  'GET /api/machines': json([]),
  'GET /api/washer-loads': json([]),
}

const rowOf = async (cycleId: string) =>
  within((await screen.findByText(cycleId)).closest('tr')!)

test('shows readable results and fault codes, and who reviewed a record', async () => {
  fakeBackend({
    ...washingPage,
    'GET /api/auth/me': technician,
    'GET /api/cycle-records/unmatched': json([
      record,
      { ...reviewed, cycleId: 'WD-1-1767225600-2', faultCode: 'NEW_CODE' },
    ]),
  })
  renderApp('/washer-loads')

  const open = await rowOf('WD-1-1767225600-1')
  expect(open.getByText('Failed')).toBeDefined()
  expect(open.getByText('Door opened')).toBeDefined()
  expect(open.getByText('Not reviewed')).toBeDefined()
  const done = await rowOf('WD-1-1767225600-2')
  expect(done.getByText('NEW_CODE')).toBeDefined()
  expect(done.getByText('Reviewed')).toBeDefined()
  expect(done.getByText('Reason: Test run')).toBeDefined()
  expect(screen.queryByRole('button', { name: /^Review/ })).toBeNull()
})

test('a supervisor reviews a record with a reason', async () => {
  const answers: Parameters<typeof fakeBackend>[0] = {
    ...washingPage,
    'GET /api/auth/me': supervisor,
    'GET /api/cycle-records/unmatched': json([record]),
    'POST /api/cycle-records/WD-1-1767225600-1/review': () => {
      answers['GET /api/cycle-records/unmatched'] = json([reviewed])
      return json(reviewed)()
    },
  }
  const fetchMock = fakeBackend(answers)
  renderApp('/washer-loads')

  await userEvent.click(await screen.findByRole('button', { name: `Review ${record.cycleId}` }))
  await userEvent.type(screen.getByLabelText('Reason'), 'Test run')
  await userEvent.click(screen.getByRole('button', { name: 'Mark as reviewed' }))
  const dialog = screen.getByRole('dialog', { name: 'Mark this record as reviewed?' })
  expect(dialog.textContent).toContain(record.cycleId)
  expect(dialog.textContent).toContain('Reason: Test run')
  await userEvent.click(within(dialog).getByRole('button', { name: 'Mark as reviewed' }))

  expect(await screen.findByText('Reason: Test run')).toBeDefined()
  expect(screen.queryByRole('button', { name: 'Mark as reviewed' })).toBeNull()
  expect(fetchMock).toHaveBeenCalledWith(
    '/api/cycle-records/WD-1-1767225600-1/review',
    expect.objectContaining({ body: '{"reason":"Test run"}' }),
  )
})

test('shows the review of someone else who was faster', async () => {
  const answers: Parameters<typeof fakeBackend>[0] = {
    ...washingPage,
    'GET /api/auth/me': supervisor,
    'GET /api/cycle-records/unmatched': json([record]),
    'POST /api/cycle-records/WD-1-1767225600-1/review': () => {
      answers['GET /api/cycle-records/unmatched'] = json([reviewed])
      return problem(409, 'ALREADY_REVIEWED', 'This record was already reviewed.')()
    },
  }
  fakeBackend(answers)
  renderApp('/washer-loads')

  await userEvent.click(await screen.findByRole('button', { name: `Review ${record.cycleId}` }))
  await userEvent.type(screen.getByLabelText('Reason'), 'Late{Enter}')
  const dialog = screen.getByRole('dialog')
  await userEvent.click(within(dialog).getByRole('button', { name: 'Mark as reviewed' }))

  expect((await screen.findByRole('alert')).textContent).toBe('This record was already reviewed.')
  expect(await screen.findByText('Reason: Test run')).toBeDefined()
})

test('scanning into the reason field never reviews a record', async () => {
  const fetchMock = fakeBackend({
    ...washingPage,
    'GET /api/auth/me': supervisor,
    'GET /api/cycle-records/unmatched': json([record]),
  })
  renderApp('/washer-loads')

  await userEvent.click(await screen.findByRole('button', { name: `Review ${record.cycleId}` }))
  await userEvent.type(screen.getByLabelText('Reason'), 'SET-1{Enter}')
  expect(screen.getByRole('dialog')).toBeDefined()
  // The next scan goes to the focused button, which is Cancel.
  await userEvent.keyboard('SET-2{Enter}')

  expect(screen.queryByRole('dialog')).toBeNull()
  expect(fetchMock.mock.calls.filter(([, init]) => init?.method === 'POST')).toEqual([])
})
