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

  const row = (await screen.findByRole('link', { name: 'SET-1' })).closest('tr')!
  expect(within(row).getByText('Used and returned')).toBeDefined()
  expect(within(row).getByText('CASE-0001')).toBeDefined()
  // Now in storage again, but in a later round than the affected one.
  expect(within(row).getByText('Storage')).toBeDefined()
  expect(within(row).getByText('round 2')).toBeDefined()
  expect(within(row).getByText('in round 1')).toBeDefined()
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
