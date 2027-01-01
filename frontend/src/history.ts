import type { HistoryEvent } from './api/types.ts'
import { valueLabel } from './labels.ts'

type Values = Record<string, unknown>

interface EventText {
  title: string
  details?: string[]
  /** The fields that the title and the details already show. */
  shown: string[]
}

const EVENT_TEXTS: Record<string, (after: Values, before: Values) => EventText> = {
  SET_REGISTERED: (after) => ({
    title: `Registered as ${after.name}`,
    details: [`Barcode ${after.barcode}`, `Started in ${valueLabel(after.state)}`],
    shown: ['name', 'barcode', 'state'],
  }),
  SET_STATE_CHANGED: (after, before) => ({
    title: `Moved from ${valueLabel(before.state)} to ${valueLabel(after.state)}`,
    shown: ['state'],
  }),
  SET_ADDED_TO_LOAD: (after) => loadText('Added to', after),
  SET_REMOVED_FROM_LOAD: (_, before) => loadText('Removed from', before),
  SET_INSPECTED: (after) => ({
    title: `Inspection: ${valueLabel(after.inspection)}`,
    shown: ['inspection'],
  }),
  SET_ISSUED: (after) => ({
    title: `Issued to ${after.caseReference}`,
    details: [
      `Sterilized in load ${after.sterilizerLoad}`,
      `Indicator result at that time: ${valueLabel(after.indicator)}`,
    ],
    shown: ['caseReference', 'sterilizerLoad', 'indicator'],
  }),
  SET_RECALLED: (after) => ({
    title: `Affected by the recall of sterilizer load ${after.sterilizerLoad}`,
    details: [
      `The load was used in round ${after.affectedRound}`,
      `At the recall the set was in: ${valueLabel(after.state)}`,
    ],
    shown: ['sterilizerLoad', 'affectedRound', 'state'],
  }),
}

/** Nothing may be hidden: fields and actions without a text of their own are listed as they are. */
export function describeEvent(event: HistoryEvent): { title: string; details: string[] } {
  const before = event.before ?? {}
  const { after } = event
  const { title, details = [], shown } = EVENT_TEXTS[event.action]?.(after, before) ?? {
    title: event.action,
    shown: [],
  }
  return {
    title,
    details: [
      ...roundDetails(before.round, after.round),
      ...details,
      ...otherFields(before, shown, ' before'),
      ...otherFields(after, shown, ''),
    ],
  }
}

function loadText(verb: string, values: Values): EventText {
  return 'washerLoad' in values
    ? { title: `${verb} washer load ${values.washerLoad}`, shown: ['washerLoad'] }
    : { title: `${verb} sterilizer load ${values.sterilizerLoad}`, shown: ['sterilizerLoad'] }
}

function roundDetails(before: unknown, after: unknown): string[] {
  if (before !== undefined && after !== undefined && before !== after) {
    return [`Round ${before} ended, round ${after} started`]
  }
  const round = after ?? before
  return round === undefined ? [] : [`Round ${round}`]
}

function otherFields(values: Values, shown: string[], suffix: string): string[] {
  return Object.entries(values)
    .filter(([field]) => field !== 'round' && !shown.includes(field))
    .map(([field, value]) => `${field}${suffix}: ${valueLabel(value)}`)
}
