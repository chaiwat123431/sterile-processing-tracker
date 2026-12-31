import { useQuery } from '@tanstack/react-query'
import { Link, useParams } from 'react-router'
import { recallQuery } from '../api/queries.ts'
import type { Position, RecallCategory, RecallReport } from '../api/types.ts'
import { IndicatorBadge, StateBadge } from '../components/badges.tsx'
import { QueryResult } from '../components/errors.tsx'
import { SterilizerLoadTable } from '../components/SterilizerLoadTable.tsx'
import { Badge, Card, Page, Table, type Tone } from '../components/ui.tsx'
import { formatTime } from '../labels.ts'

const CATEGORIES: Record<RecallCategory, { label: string; tone: Tone }> = {
  IN_USE: { label: 'In use now', tone: 'bad' },
  USED_AND_RETURNED: { label: 'Used and returned', tone: 'warning' },
  QUARANTINED: { label: 'Stopped in storage', tone: 'info' },
  RETURNED_UNUSED: { label: 'Returned unused', tone: 'neutral' },
}

export function RecallReportPage() {
  const { id = '' } = useParams()
  const recall = useQuery(recallQuery(id))

  return (
    <Page title={`Recall of sterilizer load ${id}`}>
      <QueryResult query={recall}>
        {(report) => (
          <>
            <Summary report={report} />
            <AffectedSets report={report} />
            <LoadsToReview report={report} />
          </>
        )}
      </QueryResult>
    </Page>
  )
}

function Summary({ report }: { report: RecallReport }) {
  const { counts } = report
  return (
    <Card title="Summary">
      <dl className="grid gap-x-6 gap-y-2 sm:grid-cols-[max-content_1fr] [&_dt]:font-medium">
        <dt>Reason</dt>
        <dd>{report.reason}</dd>
        <dt>Recalled</dt>
        <dd>{formatTime(report.recalledAt)}</dd>
        <dt>Load</dt>
        <dd>
          <Link
            to={`/sterilizer-loads/${report.loadId}`}
            className="font-medium text-teal-900 underline"
          >
            Load {report.loadId}
          </Link>{' '}
          on {report.machineId}, started {formatTime(report.startedAt)}
        </dd>
        <dt>Indicator</dt>
        <dd>
          <IndicatorBadge result={report.indicatorResult} />
        </dd>
      </dl>
      <ul aria-label="Number of sets" className="grid grid-cols-2 gap-3 md:grid-cols-4">
        <Count category="IN_USE" count={counts.inUse} />
        <Count category="USED_AND_RETURNED" count={counts.usedAndReturned} />
        <Count category="QUARANTINED" count={counts.quarantined} />
        <Count category="RETURNED_UNUSED" count={counts.returnedUnused} />
      </ul>
    </Card>
  )
}

function Count({ category, count }: { category: RecallCategory; count: number }) {
  return (
    <li className="rounded-md border border-slate-300 p-3">
      <span className="block text-2xl font-semibold">{count}</span>
      {CATEGORIES[category].label}
    </li>
  )
}

function AffectedSets({ report }: { report: RecallReport }) {
  return (
    <Card title={`Affected sets (${report.sets.length})`}>
      <p>The most urgent sets come first. “Now” is where the set is at this moment.</p>
      <Table
        label="Affected sets"
        columns={['Set', 'What happened', 'Now', 'At the recall', 'Case', 'Used']}
      >
        {report.sets.map((set) => (
          <tr key={set.barcode}>
            <td>
              <Link to={`/sets/${set.barcode}`}>{set.barcode}</Link>
              <span className="block text-sm">{set.name}</span>
            </td>
            <td>
              <Badge tone={CATEGORIES[set.category].tone}>{CATEGORIES[set.category].label}</Badge>
              <span className="block text-sm">in round {set.affectedRound}</span>
            </td>
            <td>
              <PositionCell position={set.now} />
            </td>
            <td>
              <PositionCell position={set.atRecall} />
            </td>
            <td className="whitespace-nowrap">{set.caseReference ?? '–'}</td>
            <td>{formatTime(set.usedAt)}</td>
          </tr>
        ))}
      </Table>
    </Card>
  )
}

function PositionCell({ position }: { position: Position }) {
  return (
    <>
      <StateBadge state={position.state} />
      <span className="block text-sm">round {position.round}</span>
    </>
  )
}

function LoadsToReview({ report }: { report: RecallReport }) {
  return (
    <Card title={`Other loads to review (${report.loadsToReview.length})`}>
      {report.loadsToReview.length === 0 ? (
        <p>There are none.</p>
      ) : (
        <>
          <p>
            The sterilizer may have failed in these loads too. This recall does not include them. A
            supervisor decides about each one.
          </p>
          <SterilizerLoadTable label="Loads to review" loads={report.loadsToReview} />
        </>
      )}
    </Card>
  )
}
