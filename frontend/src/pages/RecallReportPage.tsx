import { useQuery } from '@tanstack/react-query'
import type { ReactNode } from 'react'
import { useParams } from 'react-router'
import { recallQuery } from '../api/queries.ts'
import type { Position, RecallCategory, RecalledSet, RecallReport } from '../api/types.ts'
import { ResultBadge, StateBadge } from '../components/badges.tsx'
import { QueryResult } from '../components/errors.tsx'
import { SterilizerLoadTable } from '../components/SterilizerLoadTable.tsx'
import { Card, Page, Table, TextLink } from '../components/ui.tsx'
import { formatTime, plural } from '../labels.ts'

export function RecallReportPage() {
  const { id = '' } = useParams()
  const recall = useQuery(recallQuery(id))

  return (
    <Page title={`Recall of sterilizer load ${id}`}>
      <QueryResult query={recall}>
        {(report) => {
          const inCategory = (category: RecallCategory) =>
            report.sets.filter((set) => set.category === category)
          const returned = inCategory('USED_AND_RETURNED')
          const quarantined = inCategory('QUARANTINED')
          const unused = inCategory('RETURNED_UNUSED')
          return (
            <>
              <Summary report={report} />
              <SetsInUse sets={inCategory('IN_USE')} />
              <Card
                title={plural(returned.length, 'set was used and returned', 'sets were used and returned')}
              >
                <UsedSets sets={returned} />
              </Card>
              <Card
                title={plural(
                  quarantined.length,
                  'set was moved from storage to quarantine',
                  'sets were moved from storage to quarantine',
                )}
              >
                <UnusedSets label="Sets moved to quarantine" sets={quarantined} />
              </Card>
              <Card
                title={plural(
                  unused.length,
                  'set had left storage without being used',
                  'sets had left storage without being used',
                )}
              >
                <UnusedSets label="Sets returned unused" sets={unused} />
              </Card>
              <LoadsToReview report={report} />
            </>
          )
        }}
      </QueryResult>
    </Page>
  )
}

function Summary({ report }: { report: RecallReport }) {
  return (
    <section
      aria-label="Summary"
      className="overflow-hidden rounded-lg border border-recall bg-white"
    >
      <div className="bg-recall p-4 text-white">
        {/* A supervisor can also recall a load that has not failed (DR-014). */}
        <p className="text-xl font-semibold">
          Sterilizer load {report.loadId} on {report.machineId}{' '}
          {report.indicatorResult === 'FAIL' ? 'failed' : 'was recalled'}
        </p>
        <p>Reason: {report.reason}</p>
      </div>
      <dl className="grid grid-cols-[max-content_1fr] gap-x-6 gap-y-2 p-4 [&_dt]:font-medium">
        <dt>Recalled</dt>
        <dd>{formatTime(report.recalledAt)}</dd>
        <dt>Cycle started</dt>
        <dd>{formatTime(report.startedAt)}</dd>
        <dt>Indicator</dt>
        <dd>
          <ResultBadge result={report.indicatorResult} />
        </dd>
        <dt>Affected</dt>
        <dd>{plural(report.sets.length, 'set', 'sets')}</dd>
        <dt>Load</dt>
        <dd>
          <TextLink to={`/sterilizer-loads/${report.loadId}`}>Load {report.loadId}</TextLink>
        </dd>
      </dl>
    </section>
  )
}

/** The most urgent part of the report, so it is larger than the rest. */
function SetsInUse({ sets }: { sets: RecalledSet[] }) {
  const title = plural(sets.length, 'set is in use now', 'sets are in use now')
  if (sets.length === 0) {
    return <Card title={title} />
  }
  return (
    <section
      aria-labelledby="in-use"
      className="space-y-4 rounded-lg border-2 border-recall bg-white p-4"
    >
      <h2 id="in-use" className="text-3xl font-semibold text-recall">
        {title}
      </h2>
      <ul className="divide-y divide-line">
        {sets.map((set) => (
          <li key={set.barcode} className="grid gap-x-6 gap-y-2 py-3 sm:grid-cols-3">
            <div>
              <p className="text-sm text-muted">Case</p>
              <p className="text-2xl font-semibold">{set.caseReference}</p>
              <p className="text-sm">used {formatTime(set.usedAt)}</p>
            </div>
            <div>
              <p className="text-sm text-muted">Set</p>
              <p className="text-2xl">
                <TextLink to={`/sets/${set.barcode}`}>{set.barcode}</TextLink>
              </p>
              <p className="text-sm">
                {set.name}, affected round {set.affectedRound}
              </p>
            </div>
            <div>
              <p className="text-sm text-muted">At the recall</p>
              <PositionText position={set.atRecall} />
            </div>
          </li>
        ))}
      </ul>
    </section>
  )
}

function UsedSets({ sets }: { sets: RecalledSet[] }) {
  return (
    sets.length > 0 && (
      <Table
        label="Used and returned sets"
        columns={['Case', 'Used', 'Set', 'Affected round', 'Now', 'At the recall']}
      >
        {sets.map((set) => (
          <tr key={set.barcode}>
            <td className="font-semibold whitespace-nowrap">{set.caseReference}</td>
            <td>{formatTime(set.usedAt)}</td>
            <SetCells set={set} />
          </tr>
        ))}
      </Table>
    )
  )
}

function UnusedSets({ label, sets }: { label: string; sets: RecalledSet[] }) {
  return (
    sets.length > 0 && (
      <Table label={label} columns={['Set', 'Affected round', 'Now', 'At the recall']}>
        {sets.map((set) => (
          <tr key={set.barcode}>
            <SetCells set={set} />
          </tr>
        ))}
      </Table>
    )
  )
}

function SetCells({ set }: { set: RecalledSet }) {
  return (
    <>
      <td>
        <TextLink to={`/sets/${set.barcode}`}>{set.barcode}</TextLink>
        <span className="block text-sm">{set.name}</span>
      </td>
      <td>{set.affectedRound}</td>
      <td>
        <PositionText position={set.now} />
      </td>
      <td>
        <PositionText position={set.atRecall} />
      </td>
    </>
  )
}

function PositionText({ position }: { position: Position }): ReactNode {
  return (
    <>
      <StateBadge state={position.state} />
      <span className="block text-sm">round {position.round}</span>
    </>
  )
}

function LoadsToReview({ report }: { report: RecallReport }) {
  const { loadsToReview } = report
  return (
    <Card title={plural(loadsToReview.length, 'other load to review', 'other loads to review')}>
      {loadsToReview.length > 0 && (
        <>
          <p>
            The sterilizer may have failed in these loads too. This recall does not include them. A
            supervisor decides about each one.
          </p>
          <SterilizerLoadTable label="Loads to review" loads={loadsToReview} />
        </>
      )}
    </Card>
  )
}
