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

const VALUE_LABELS: Record<string, string> = { ...STATE_LABELS, ...RESULT_LABELS }

/** A newer washer can send codes that are not known here. They are shown as they are. */
export function faultLabel(code: string): string {
  return FAULT_LABELS[code] ?? code
}

/** For the values in the history, where the type of a value is not known. */
export function valueLabel(value: unknown): string {
  return VALUE_LABELS[String(value)] ?? String(value)
}

/** Messages of the server contain codes, for example "The set must be in STORAGE". */
export function withReadableCodes(message: string): string {
  return message.replace(/\b[A-Z_]+\b/g, (word) =>
    word in VALUE_LABELS ? `“${VALUE_LABELS[word]}”` : word,
  )
}

/** For example "1 set is", "2 sets are" or "No sets are". */
export function plural(count: number, one: string, many: string): string {
  if (count === 0) {
    return `No ${many}`
  }
  return `${count} ${count === 1 ? one : many}`
}

const dateTime = new Intl.DateTimeFormat('en-GB', {
  dateStyle: 'medium',
  timeStyle: 'short',
})

export function formatTime(time: string | null): string {
  return time ? dateTime.format(new Date(time)) : '–'
}
