import { useMutation, useQuery } from '@tanstack/react-query'
import { Link, useParams } from 'react-router'
import { post } from '../api/client.ts'
import { historyQuery, setPath, setQuery } from '../api/queries.ts'
import { useIsSupervisor } from '../api/session.ts'
import type { Round, SetDetails } from '../api/types.ts'
import { StateBadge } from '../components/badges.tsx'
import { ChangeError, QueryResult } from '../components/errors.tsx'
import { ReasonForm } from '../components/ReasonForm.tsx'
import { Button, Card, Page, Table } from '../components/ui.tsx'
import { actionLabel, describeValues, formatTime } from '../labels.ts'

export function SetPage() {
  const { barcode = '' } = useParams()
  const set = useQuery(setQuery(barcode))

  return (
    <Page title={`Set ${barcode}`}>
      <QueryResult query={set}>
        {(details) => (
          <>
            <p className="flex items-center gap-3">
              {details.name} <StateBadge state={details.state} />
            </p>
            <NextStep set={details} />
            <Rounds rounds={details.rounds} />
            <History barcode={details.barcode} />
          </>
        )}
      </QueryResult>
    </Page>
  )
}

function NextStep({ set }: { set: SetDetails }) {
  const isSupervisor = useIsSupervisor()
  const returnSet = useMutation({
    mutationFn: (reason: string | null) =>
      post(`${setPath(set.barcode)}/state`, {
        state: 'DECONTAMINATION',
        version: set.version,
        reason,
      }),
  })
  const search = `?barcode=${encodeURIComponent(set.barcode)}`

  return (
    <Card title="Next step">
      <ChangeError error={returnSet.error} />
      {set.state === 'DECONTAMINATION' && (
        <p>
          Scan this set into a <TextLink to="/washer-loads">washer load</TextLink>.
        </p>
      )}
      {set.state === 'WASHING' && <p>Waiting for the cycle record of the washer.</p>}
      {set.state === 'INSPECTION' && (
        <p>
          <TextLink to={`/inspection${search}`}>Inspect this set</TextLink>. After a pass, scan it
          into a <TextLink to="/sterilizer-loads">sterilizer load</TextLink>.
        </p>
      )}
      {set.state === 'STERILIZATION' && <p>Waiting for the cycle result of the sterilizer.</p>}
      {set.state === 'STORAGE' && (
        <>
          <p>
            <TextLink to={`/issue${search}`}>Issue this set to a case</TextLink>, or send it back
            unused:
          </p>
          <ReasonForm
            button="Send to decontamination"
            hint="For example damaged packaging."
            isPending={returnSet.isPending}
            error={returnSet.error}
            onSubmit={(reason) => returnSet.mutate(reason)}
          />
        </>
      )}
      {set.state === 'IN_USE' && (
        <Button disabled={returnSet.isPending} onClick={() => returnSet.mutate(null)}>
          Return after use to decontamination
        </Button>
      )}
      {set.state === 'QUARANTINE' &&
        (isSupervisor ? (
          <>
            <p>Release this set from quarantine, so that it is reprocessed:</p>
            <ReasonForm
              button="Release to decontamination"
              hint="Why can this set be released?"
              isPending={returnSet.isPending}
              error={returnSet.error}
              onSubmit={(reason) => returnSet.mutate(reason)}
            />
          </>
        ) : (
          <p>Only a supervisor can release this set from quarantine.</p>
        ))}
    </Card>
  )
}

function TextLink({ to, children }: { to: string; children: string }) {
  return (
    <Link to={to} className="font-medium text-teal-900 underline">
      {children}
    </Link>
  )
}

function Rounds({ rounds }: { rounds: Round[] }) {
  return (
    <Card title="Reprocessing rounds">
      <Table
        label="Reprocessing rounds"
        columns={['Round', 'Started', 'Washer load', 'Inspection', 'Sterilizer load', 'Case', 'Used']}
      >
        {rounds.toReversed().map((round) => (
          <tr key={round.number}>
            <td>{round.number}</td>
            <td>{formatTime(round.startedAt)}</td>
            <td>
              <LoadLink path="/washer-loads" id={round.washerLoadId} />
            </td>
            <td>{round.inspectionResult ?? '–'}</td>
            <td>
              <LoadLink path="/sterilizer-loads" id={round.sterilizerLoadId} />
            </td>
            <td>{round.caseReference ?? '–'}</td>
            <td>{formatTime(round.usedAt)}</td>
          </tr>
        ))}
      </Table>
    </Card>
  )
}

function LoadLink({ path, id }: { path: string; id: number | null }) {
  return id === null ? '–' : <Link to={`${path}/${id}`}>Load {id}</Link>
}

function History({ barcode }: { barcode: string }) {
  const history = useQuery(historyQuery(barcode))
  return (
    <Card title="History">
      <QueryResult query={history}>
        {(events) => (
          <Table label="History" columns={['When', 'Who', 'What', 'Before', 'After', 'Reason']}>
            {/* Events are never changed or removed, so the index is a stable key. */}
            {events.map((event, index) => (
              <tr key={index} className="align-top">
                <td className="whitespace-nowrap">{formatTime(event.occurredAt)}</td>
                <td>{event.user ?? event.machine}</td>
                <td>{actionLabel(event.action)}</td>
                <td>{describeValues(event.before)}</td>
                <td>{describeValues(event.after)}</td>
                <td>{event.reason}</td>
              </tr>
            ))}
          </Table>
        )}
      </QueryResult>
    </Card>
  )
}
