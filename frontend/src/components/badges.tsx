import type { IndicatorResult, LoadStatus, SetState } from '../api/types.ts'
import { RESULT_LABELS, STATE_LABELS, STATUS_LABELS } from '../labels.ts'
import { Badge, type Tone } from './ui.tsx'

const STATE_TONES: Record<SetState, Tone> = {
  DECONTAMINATION: 'neutral',
  WASHING: 'info',
  INSPECTION: 'info',
  STERILIZATION: 'info',
  STORAGE: 'good',
  IN_USE: 'warning',
  QUARANTINE: 'bad',
}

const STATUS_TONES: Record<LoadStatus, Tone> = {
  OPEN: 'neutral',
  STARTED: 'info',
  PASSED: 'good',
  FAILED: 'bad',
  ABORTED: 'bad',
}

const RESULT_TONES: Record<IndicatorResult, Tone> = {
  PENDING: 'warning',
  PASS: 'good',
  FAIL: 'bad',
}

export function StateBadge({ state }: { state: SetState }) {
  return <Badge tone={STATE_TONES[state]}>{STATE_LABELS[state]}</Badge>
}

export function StatusBadge({ status }: { status: LoadStatus }) {
  return <Badge tone={STATUS_TONES[status]}>{STATUS_LABELS[status]}</Badge>
}

/** For inspections, washer cycles and indicators. */
export function ResultBadge({ result }: { result: IndicatorResult | null }) {
  return result ? <Badge tone={RESULT_TONES[result]}>{RESULT_LABELS[result]}</Badge> : '–'
}
