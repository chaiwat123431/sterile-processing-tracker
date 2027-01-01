// The shapes documented in docs/api.md.

export type Role = 'TECHNICIAN' | 'SUPERVISOR'

export interface User {
  username: string
  role: Role
}

export type SetState =
  | 'DECONTAMINATION'
  | 'WASHING'
  | 'INSPECTION'
  | 'STERILIZATION'
  | 'STORAGE'
  | 'IN_USE'
  | 'QUARANTINE'

export type Result = 'PASS' | 'FAIL'
export type IndicatorResult = 'PENDING' | Result

export interface SetSummary {
  barcode: string
  name: string
  state: SetState
}

export interface SetListItem extends SetSummary {
  version: number
}

export interface Round {
  number: number
  startedAt: string
  washerLoadId: number | null
  inspectionResult: Result | null
  sterilizerLoadId: number | null
  caseReference: string | null
  usedAt: string | null
}

export interface SetDetails extends SetListItem {
  rounds: Round[]
}

export interface HistoryEvent {
  occurredAt: string
  user: string | null
  machine: string | null
  action: string
  before: Record<string, unknown> | null
  after: Record<string, unknown>
  reason: string | null
}

export interface IssueResult {
  barcode: string
  caseReference: string
  indicatorResult: IndicatorResult
  warning: string | null
}

export type MachineType = 'WASHER' | 'STERILIZER'

export interface Machine {
  id: string
  type: MachineType
}

export type LoadStatus = 'OPEN' | 'STARTED' | 'PASSED' | 'FAILED' | 'ABORTED'

export interface Load {
  id: number
  machineId: string
  status: LoadStatus
  startedAt: string | null
  version: number
}

export interface SterilizerLoad extends Load {
  indicatorResult: IndicatorResult | null
  recalledAt: string | null
}

export type WithSets<L extends Load> = L & { sets: SetSummary[] }

export interface Review {
  reviewedAt: string
  reviewedBy: string
  reason: string
}

export interface UnmatchedRecord {
  cycleId: string
  machineId: string
  cycleStartedAt: string
  result: Result
  faultCode: string | null
  receivedAt: string
  review: Review | null
}

export type RecallCategory = 'IN_USE' | 'USED_AND_RETURNED' | 'QUARANTINED' | 'RETURNED_UNUSED'

export interface Position {
  state: SetState
  round: number
}

export interface RecalledSet {
  barcode: string
  name: string
  category: RecallCategory
  affectedRound: number
  atRecall: Position
  now: Position
  caseReference: string | null
  usedAt: string | null
}

export interface RecallReport {
  loadId: number
  machineId: string
  startedAt: string
  indicatorResult: IndicatorResult
  recalledAt: string
  reason: string
  counts: { inUse: number; usedAndReturned: number; quarantined: number; returnedUnused: number }
  sets: RecalledSet[]
  loadsToReview: SterilizerLoad[]
}
