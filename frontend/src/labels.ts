import type { IndicatorResult, LoadStatus, SetState } from './api/types.ts'

export const STATE_LABELS: Record<SetState, string> = {
  DECONTAMINATION: 'Decontamination',
  WASHING: 'Washing',
  INSPECTION: 'Inspection',
  STERILIZATION: 'Sterilization',
  STORAGE: 'Storage',
  IN_USE: 'In use',
  QUARANTINE: 'Quarantine',
}

export const STATUS_LABELS: Record<LoadStatus, string> = {
  OPEN: 'Open',
  STARTED: 'Started',
  PASSED: 'Passed',
  FAILED: 'Failed',
  ABORTED: 'Aborted',
}

export const INDICATOR_LABELS: Record<IndicatorResult, string> = {
  PENDING: 'Pending',
  PASS: 'Passed',
  FAIL: 'Failed',
}

const ACTION_LABELS: Record<string, string> = {
  SET_REGISTERED: 'Registered',
  SET_STATE_CHANGED: 'Moved',
  SET_ADDED_TO_LOAD: 'Added to load',
  SET_REMOVED_FROM_LOAD: 'Removed from load',
  SET_INSPECTED: 'Inspected',
  SET_ISSUED: 'Issued to case',
  SET_RECALLED: 'Affected by a recall',
}

const FIELD_LABELS: Record<string, string> = {
  round: 'round',
  affectedRound: 'affected round',
  washerLoad: 'washer load',
  sterilizerLoad: 'sterilizer load',
  inspection: 'inspection',
  indicator: 'indicator',
  caseReference: 'case',
  state: 'state',
}

export function actionLabel(action: string): string {
  return ACTION_LABELS[action] ?? action
}

/** For example "state: Storage, round: 1". */
export function describeValues(values: Record<string, unknown> | null): string {
  return Object.entries(values ?? {})
    .filter(([field]) => field in FIELD_LABELS)
    .map(([field, value]) => `${FIELD_LABELS[field]}: ${stateLabel(String(value))}`)
    .join(', ')
}

function stateLabel(value: string): string {
  return STATE_LABELS[value as SetState] ?? value
}

const dateTime = new Intl.DateTimeFormat('en-GB', {
  dateStyle: 'medium',
  timeStyle: 'short',
})

export function formatTime(time: string | null): string {
  return time ? dateTime.format(new Date(time)) : '–'
}
