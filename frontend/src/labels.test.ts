import { expect, test } from 'vitest'
import { describeValues, faultLabel, withReadableCodes } from './labels.ts'

test('shows readable fault codes and keeps unknown ones', () => {
  expect(faultLabel('DOOR_OPENED')).toBe('Door opened')
  expect(faultLabel('PUMP_BLOCKED')).toBe('PUMP_BLOCKED')
})

test('uses the same words for results in the history', () => {
  expect(describeValues({ round: 1, inspection: 'PASS' })).toBe('round: 1, inspection: Passed')
})

test('replaces known codes in messages of the server', () => {
  expect(withReadableCodes('The set must be in INSPECTION, but it is in IN_USE.')).toBe(
    'The set must be in “Inspection”, but it is in “In use”.',
  )
  expect(withReadableCodes('The ID is not valid.')).toBe('The ID is not valid.')
})
