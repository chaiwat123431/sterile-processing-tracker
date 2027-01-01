import { useQueries, useQuery, type UseQueryResult } from '@tanstack/react-query'
import { useNavigate } from 'react-router'
import {
  recallQuery,
  setQuery,
  setsQuery,
  sterilizerLoadsQuery,
  unmatchedRecordsQuery,
} from '../api/queries.ts'
import type { RecallReport, SetDetails, SetState } from '../api/types.ts'
import { ErrorBox, QueryResult } from '../components/errors.tsx'
import { ScanForm } from '../components/ScanForm.tsx'
import { Card, Page, TextLink } from '../components/ui.tsx'
import { describeLoadError } from '../errorMessages.ts'
import { plural, STATE_LABELS } from '../labels.ts'
import { STATE_TONES, TONES, type Tone } from '../tones.ts'

export function OverviewPage() {
  const navigate = useNavigate()

  return (
    <Page title="Overview">
      <ScanForm
        label="Find a set"
        button="Open"
        onScan={(barcode) => navigate(`/sets/${encodeURIComponent(barcode)}`)}
      />
      <NeedsAttention />
      <SetsPerState />
    </Page>
  )
}

function NeedsAttention() {
  const sets = useQuery(setsQuery)
  const loads = useQuery(sterilizerLoadsQuery)
  const records = useQuery(unmatchedRecordsQuery)
  // The lists do not say if a set was inspected or what became of a recall.
  const setsInInspection = useQueries({
    queries: (sets.data ?? [])
      .filter((set) => set.state === 'INSPECTION')
      .map((set) => setQuery(set.barcode)),
  })
  const recalls = useQueries({
    queries: (loads.data ?? [])
      .filter((load) => load.recalledAt !== null)
      .map((load) => recallQuery(String(load.id))),
  })

  const queries = [sets, loads, records, ...setsInInspection, ...recalls]
  const error = queries.find((query) => query.error)?.error
  const isPending = queries.some((query) => query.isPending)

  const waiting = loads.data?.filter((load) => load.indicatorResult === 'PENDING').length
  const toInspect = sets.data && countLoaded(setsInInspection, isToInspect)
  const unmatched = records.data?.filter((record) => record.review === null).length
  const openRecalls = loads.data && countLoaded(recalls, isOpen)
  const nothingToDo = [waiting, toInspect, unmatched, openRecalls].every((count) => count === 0)

  return (
    <Card title="Needs attention">
      {error && <ErrorBox>{describeLoadError(error)}</ErrorBox>}
      {isPending && <p role="status">Loading…</p>}
      {nothingToDo && !error && <p>Nothing needs attention right now.</p>}
      {/* The most urgent first. */}
      <ul className="space-y-2 empty:hidden">
        <Task
          tone="bad"
          count={openRecalls}
          text={[
            'recall has sets that are still in use or in quarantine',
            'recalls have sets that are still in use or in quarantine',
          ]}
          link="Show recalls"
          to="/recalls"
        />
        <Task
          tone="warning"
          count={waiting}
          text={['load is waiting for an indicator result', 'loads are waiting for an indicator result']}
          link="Show loads"
          to="/recalls"
        />
        <Task
          count={toInspect}
          text={['set has to be inspected', 'sets have to be inspected']}
          link="Go to inspection"
          to="/inspection"
        />
        <Task
          count={unmatched}
          text={[
            'cycle record without a washer load has to be reviewed',
            'cycle records without a washer load have to be reviewed',
          ]}
          link="Show records"
          to="/washer-loads"
        />
      </ul>
    </Card>
  )
}

function Task({
  tone = 'neutral',
  count,
  text: [one, many],
  link,
  to,
}: {
  tone?: Tone
  count: number | undefined
  text: [one: string, many: string]
  link: string
  to: string
}) {
  return count ? (
    <li
      className={`flex flex-wrap items-center justify-between gap-x-6 rounded-md px-3 ${TONES[tone]}`}
    >
      <span>{plural(count, one, many)}</span>
      <TextLink to={to}>{link}</TextLink>
    </li>
  ) : null
}

/** Undefined while an answer is missing, because a number that is too low looks like good news. */
function countLoaded<T>(
  queries: UseQueryResult<T>[],
  matches: (data: T) => boolean,
): number | undefined {
  const loaded = queries.flatMap((query) => (query.data === undefined ? [] : [query.data]))
  return loaded.length === queries.length ? loaded.filter(matches).length : undefined
}

function isToInspect(set: SetDetails): boolean {
  return set.state === 'INSPECTION' && set.rounds.at(-1)?.inspectionResult !== 'PASS'
}

/** A set that left the affected round has gone back to decontamination (DR-028). */
function isOpen(report: RecallReport): boolean {
  return report.sets.some((set) => set.now.round === set.affectedRound)
}

function SetsPerState() {
  const sets = useQuery(setsQuery)
  return (
    <Card title="Where the sets are now">
      <QueryResult query={sets}>
        {(all) => (
          <ul aria-label="Number of sets" className="grid grid-cols-2 gap-3 sm:grid-cols-4 xl:grid-cols-7">
            {(Object.keys(STATE_LABELS) as SetState[]).map((state) => (
              <StateCount
                key={state}
                state={state}
                count={all.filter((set) => set.state === state).length}
              />
            ))}
          </ul>
        )}
      </QueryResult>
    </Card>
  )
}

const COLOURED_STATES: SetState[] = ['STORAGE', 'IN_USE', 'QUARANTINE']

function StateCount({ state, count }: { state: SetState; count: number }) {
  const tone = count > 0 && COLOURED_STATES.includes(state) ? STATE_TONES[state] : 'neutral'
  return (
    <li className={`rounded-md px-2.5 py-3 ${TONES[tone]}`}>
      <span className="block text-2xl font-semibold">{count}</span> {STATE_LABELS[state]}
    </li>
  )
}
