import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { expect, test } from 'vitest'
import { fakeBackend, json, renderApp, supervisor, technician } from './testBackend.tsx'

const load = {
  id: 3,
  machineId: 'ST-1',
  status: 'PASSED',
  indicatorResult: 'PENDING',
  startedAt: '2026-01-01T10:00:00Z',
  recalledAt: null,
  version: 4,
  sets: [],
}

const report = {
  loadId: 3,
  machineId: 'ST-1',
  startedAt: '2026-01-01T10:00:00Z',
  indicatorResult: 'PENDING',
  recalledAt: '2026-01-02T08:00:00Z',
  reason: 'Wrong cycle result',
  counts: { inUse: 0, usedAndReturned: 1, quarantined: 0, returnedUnused: 0 },
  sets: [
    {
      barcode: 'SET-1',
      name: 'Basic set',
      category: 'USED_AND_RETURNED',
      affectedRound: 1,
      atRecall: { state: 'IN_USE', round: 1 },
      now: { state: 'STORAGE', round: 2 },
      caseReference: 'CASE-0001',
      usedAt: '2026-01-01T14:00:00Z',
    },
  ],
  loadsToReview: [{ ...load, id: 2 }],
}

test('a recall by hand sends the reason and opens the report', async () => {
  const fetchMock = fakeBackend({
    'GET /api/auth/me': supervisor,
    'GET /api/sterilizer-loads/3': json(load),
    'POST /api/sterilizer-loads/3/recall': json(report),
    'GET /api/sterilizer-loads/3/recall': json(report),
  })
  renderApp('/sterilizer-loads/3')

  await userEvent.type(await screen.findByLabelText('Reason'), 'Wrong cycle result')
  await userEvent.click(screen.getByRole('button', { name: 'Recall load' }))
  const dialog = screen.getByRole('dialog', { name: 'Recall load 3?' })
  expect(dialog.textContent).toContain('Reason: Wrong cycle result')
  await userEvent.click(within(dialog).getByRole('button', { name: 'Recall load' }))

  const section = within(
    await screen.findByRole('region', { name: '1 set was used and returned' }),
  )
  const row = within(section.getByRole('link', { name: 'SET-1' }).closest('tr')!)
  expect(row.getByText('CASE-0001')).toBeDefined()
  // Now in storage again, but in a later round than the affected one.
  expect(row.getAllByRole('cell').map((cell) => cell.textContent).slice(3)).toEqual([
    '1',
    'Storageround 2',
    'In useround 1',
  ])
  expect(screen.getByRole('heading', { name: 'No sets are in use now' })).toBeDefined()
  expect(screen.getByText('Sterilizer load 3 on ST-1 was recalled')).toBeDefined()
  expect(screen.getByRole('link', { name: 'Load 2' })).toBeDefined()
  expect(fetchMock).toHaveBeenCalledWith(
    '/api/sterilizer-loads/3/recall',
    expect.objectContaining({ body: '{"reason":"Wrong cycle result"}' }),
  )
})

test('a technician can neither record an indicator nor recall a load', async () => {
  fakeBackend({ 'GET /api/auth/me': technician, 'GET /api/sterilizer-loads/3': json(load) })
  renderApp('/sterilizer-loads/3')

  expect(await screen.findByText(/Only a supervisor can record/)).toBeDefined()
  expect(screen.queryByRole('radio')).toBeNull()
  expect(screen.queryByRole('button', { name: 'Recall load' })).toBeNull()
})

test('a passed indicator can only be corrected to failed', async () => {
  fakeBackend({
    'GET /api/auth/me': supervisor,
    'GET /api/sterilizer-loads/3': json({ ...load, indicatorResult: 'PASS' }),
  })
  renderApp('/sterilizer-loads/3')

  expect(await screen.findByRole('radio', { name: /Fail/ })).toBeDefined()
  expect(screen.queryByRole('radio', { name: /Pass/ })).toBeNull()
})

test('the menu marks a recall report as part of the recalls', async () => {
  fakeBackend({
    'GET /api/auth/me': technician,
    'GET /api/sterilizer-loads/3/recall': json(report),
  })
  renderApp('/sterilizer-loads/3/recall')

  const menu = await screen.findByRole('navigation', { name: 'Main' })
  expect(within(menu).getByRole('link', { current: 'page' }).textContent).toBe('Recalls')
})

test('the report starts with the sets that are in use', async () => {
  const inUse = {
    ...report.sets[0],
    category: 'IN_USE',
    now: { state: 'IN_USE', round: 1 },
  }
  fakeBackend({
    'GET /api/auth/me': technician,
    'GET /api/sterilizer-loads/3/recall': json({
      ...report,
      indicatorResult: 'FAIL',
      reason: 'Biological indicator failed',
      sets: [inUse, { ...inUse, barcode: 'SET-2', caseReference: 'CASE-0002' }],
      loadsToReview: [],
    }),
  })
  renderApp('/sterilizer-loads/3/recall')

  expect(await screen.findByText('Sterilizer load 3 on ST-1 failed')).toBeDefined()
  expect(screen.getByText('Reason: Biological indicator failed')).toBeDefined()
  expect(
    screen.getAllByRole('heading', { level: 2 }).map((heading) => heading.textContent),
  ).toEqual([
    '2 sets are in use now',
    'No sets were used and returned',
    'No sets were moved from storage to quarantine',
    'No sets had left storage without being used',
    'No other loads to review',
  ])
  const first = within(screen.getByRole('region', { name: '2 sets are in use now' }))
  expect(first.getByText('CASE-0001')).toBeDefined()
  expect(first.getByText('CASE-0002')).toBeDefined()
})

test('a failed indicator is only sent after it was confirmed', async () => {
  const fetchMock = fakeBackend({
    'GET /api/auth/me': supervisor,
    'GET /api/sterilizer-loads/3': json(load),
    'POST /api/sterilizer-loads/3/indicator-result': json(load),
    'GET /api/sterilizer-loads/3/recall': json(report),
  })
  const sent = () => fetchMock.mock.calls.filter(([, init]) => init?.method === 'POST')
  renderApp('/sterilizer-loads/3')

  await userEvent.click(await screen.findByRole('radio', { name: /Failed/ }))
  await userEvent.click(screen.getByRole('button', { name: 'Save result' }))
  const dialog = screen.getByRole('dialog', { name: 'Record a failed indicator for load 3?' })
  expect(dialog.textContent).toContain('open a recall of sterilizer load 3')
  await userEvent.click(within(dialog).getByRole('button', { name: 'Cancel' }))
  expect(screen.queryByRole('dialog')).toBeNull()
  expect(sent()).toEqual([])

  await userEvent.click(screen.getByRole('button', { name: 'Save result' }))
  await userEvent.click(screen.getByRole('button', { name: 'Record and recall load' }))
  expect(await screen.findByRole('heading', { name: 'Recall of sterilizer load 3' })).toBeDefined()
  expect(sent()).toHaveLength(1)
})

test('scanning into the reason field never recalls a load', async () => {
  const fetchMock = fakeBackend({
    'GET /api/auth/me': supervisor,
    'GET /api/sterilizer-loads/3': json(load),
  })
  renderApp('/sterilizer-loads/3')

  await userEvent.type(await screen.findByLabelText('Reason'), 'SET-1{Enter}')
  expect(screen.getByRole('dialog', { name: 'Recall load 3?' })).toBeDefined()
  // The next scan goes to the focused button, which is Cancel.
  await userEvent.keyboard('SET-2{Enter}')

  expect(screen.queryByRole('dialog')).toBeNull()
  expect(fetchMock.mock.calls.filter(([, init]) => init?.method === 'POST')).toEqual([])
})
