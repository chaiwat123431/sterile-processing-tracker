import { expect, test } from 'vitest'
import type { HistoryEvent } from './api/types.ts'
import { describeEvent } from './history.ts'

function event(
  action: string,
  before: HistoryEvent['before'],
  after: HistoryEvent['after'],
): HistoryEvent {
  return { occurredAt: '2026-01-01T09:30:00Z', user: 'tech', machine: null, action, before, after, reason: null }
}

test.each([
  [
    event('SET_REGISTERED', null, { barcode: 'SET-1', name: 'Basic set', state: 'DECONTAMINATION', round: 1 }),
    'Registered as Basic set',
    ['Round 1', 'Barcode SET-1', 'Started in Decontamination'],
  ],
  [
    event('SET_STATE_CHANGED', { state: 'IN_USE', round: 1 }, { state: 'DECONTAMINATION', round: 2 }),
    'Moved from In use to Decontamination',
    ['Round 1 ended, round 2 started'],
  ],
  [
    event('SET_ADDED_TO_LOAD', { round: 1 }, { round: 1, washerLoad: 7 }),
    'Added to washer load 7',
    ['Round 1'],
  ],
  [
    event('SET_REMOVED_FROM_LOAD', { round: 1, sterilizerLoad: 3 }, { round: 1 }),
    'Removed from sterilizer load 3',
    ['Round 1'],
  ],
  [
    event('SET_INSPECTED', { round: 1 }, { round: 1, inspection: 'FAIL' }),
    'Inspection: Failed',
    ['Round 1'],
  ],
  [
    event(
      'SET_ISSUED',
      { round: 1 },
      { round: 1, caseReference: 'CASE-0001', sterilizerLoad: 3, indicator: 'PENDING' },
    ),
    'Issued to CASE-0001',
    ['Round 1', 'Sterilized in load 3', 'Indicator result at that time: Pending'],
  ],
  [
    event('SET_RECALLED', null, { sterilizerLoad: 3, affectedRound: 1, state: 'STORAGE', round: 2 }),
    'Affected by the recall of sterilizer load 3',
    ['Round 2', 'The load was used in round 1', 'At the recall the set was in: Storage'],
  ],
])('describes $action', (input, title, details) => {
  expect(describeEvent(input)).toEqual({ title, details })
})

test('hides no field and no action that it does not know', () => {
  expect(
    describeEvent(event('SET_REPAIRED', { state: 'STORAGE' }, { state: 'STORAGE', workshop: 'B' })),
  ).toEqual({
    title: 'SET_REPAIRED',
    details: ['state before: Storage', 'state: Storage', 'workshop: B'],
  })
})
