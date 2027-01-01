import { expect, test } from 'vitest'
import { faultLabel, plural, withReadableCodes } from './labels.ts'

test('shows readable fault codes and keeps unknown ones', () => {
  expect(faultLabel('DOOR_OPENED')).toBe('Door opened')
  expect(faultLabel('PUMP_BLOCKED')).toBe('PUMP_BLOCKED')
})

test('handles singular, plural and zero', () => {
  const sentence = (count: number) => plural(count, 'set is in use now', 'sets are in use now')
  expect(sentence(0)).toBe('No sets are in use now')
  expect(sentence(1)).toBe('1 set is in use now')
  expect(sentence(2)).toBe('2 sets are in use now')
})

test('replaces known codes in messages of the server', () => {
  expect(withReadableCodes('The set must be in INSPECTION, but it is in IN_USE.')).toBe(
    'The set must be in “Inspection”, but it is in “In use”.',
  )
  expect(withReadableCodes('The ID is not valid.')).toBe('The ID is not valid.')
})
