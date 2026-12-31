import type { IndicatorResult, LoadStatus, SetState } from '../api/types.ts'
import { INDICATOR_LABELS, STATE_LABELS, STATUS_LABELS } from '../labels.ts'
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

const INDICATOR_TONES: Record<IndicatorResult, Tone> = {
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

export function IndicatorBadge({ result }: { result: IndicatorResult | null }) {
  return result ? <Badge tone={INDICATOR_TONES[result]}>{INDICATOR_LABELS[result]}</Badge> : '–'
}
