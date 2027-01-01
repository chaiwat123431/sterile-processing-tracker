import type { SetState } from './api/types.ts'

export const TONES = {
  neutral: 'border border-line bg-page text-ink',
  info: 'border border-transparent bg-line text-ink',
  good: 'border border-transparent bg-good text-on-good',
  warning: 'border border-transparent bg-warning text-on-warning',
  bad: 'border border-transparent bg-bad text-on-bad',
}

export type Tone = keyof typeof TONES

export const STATE_TONES: Record<SetState, Tone> = {
  DECONTAMINATION: 'neutral',
  WASHING: 'info',
  INSPECTION: 'info',
  STERILIZATION: 'info',
  STORAGE: 'good',
  IN_USE: 'warning',
  QUARANTINE: 'bad',
}
