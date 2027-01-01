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

export const RESULT_LABELS: Record<IndicatorResult, string> = {
  PENDING: 'Pending',
  PASS: 'Passed',
  FAIL: 'Failed',
}

/** The fault codes in the cycle record format of the washer. */
const FAULT_LABELS: Record<string, string> = {
  EMERGENCY_STOP: 'Emergency stop',
  DOOR_OPENED: 'Door opened',
  CONTROL_LOOP_STALL: 'Controller paused too long',
  SENSOR_INVALID: 'Invalid sensor reading',
  SENSOR_DISAGREEMENT: 'Sensors disagree',
  TEMP_OUT_OF_RANGE: 'Temperature out of range',
  LOW_WATER_LEVEL: 'Low water level',
  HEATER_TIMEOUT: 'Temperature not reached in time',
  A0_NOT_REACHED: 'A0 value not reached',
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

const VALUE_LABELS: Record<string, string> = { ...STATE_LABELS, ...RESULT_LABELS }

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

/** A newer washer can send codes that are not known here. They are shown as they are. */
export function faultLabel(code: string): string {
  return FAULT_LABELS[code] ?? code
}

/** For example "state: Storage, round: 1". */
export function describeValues(values: Record<string, unknown> | null): string {
  return Object.entries(values ?? {})
    .filter(([field]) => field in FIELD_LABELS)
    .map(([field, value]) => `${FIELD_LABELS[field]}: ${valueLabel(String(value))}`)
    .join(', ')
}

function valueLabel(value: string): string {
  return VALUE_LABELS[value] ?? value
}

/** Messages of the server contain codes, for example "The set must be in STORAGE". */
export function withReadableCodes(message: string): string {
  return message.replace(/\b[A-Z_]+\b/g, (word) =>
    word in VALUE_LABELS ? `“${VALUE_LABELS[word]}”` : word,
  )
}

/** For example "1 set is" or "2 sets are". */
export function plural(count: number, one: string, many: string): string {
  return `${count} ${count === 1 ? one : many}`
}

const dateTime = new Intl.DateTimeFormat('en-GB', {
  dateStyle: 'medium',
  timeStyle: 'short',
})

export function formatTime(time: string | null): string {
  return time ? dateTime.format(new Date(time)) : '–'
}
