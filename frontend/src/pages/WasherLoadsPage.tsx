import { useMutation, useQuery } from '@tanstack/react-query'
import { Fragment, useState } from 'react'
import { post } from '../api/client.ts'
import { unmatchedRecordsQuery, washerLoadsQuery } from '../api/queries.ts'
import { useIsSupervisor } from '../api/session.ts'
import type { Review } from '../api/types.ts'
import { ResultBadge, StatusBadge } from '../components/badges.tsx'
import { ConfirmDialog } from '../components/ConfirmDialog.tsx'
import { ChangeError, QueryResult } from '../components/errors.tsx'
import { NewLoadForm } from '../components/NewLoadForm.tsx'
import { ReasonForm } from '../components/ReasonForm.tsx'
import { Badge, Button, Card, Page, Table, TextLink } from '../components/ui.tsx'
import { faultLabel, formatTime } from '../labels.ts'

export function WasherLoadsPage() {
  const loads = useQuery(washerLoadsQuery)

  return (
    <Page title="Washer loads">
      <NewLoadForm machineType="WASHER" apiPath="/api/washer-loads" pagePath="/washer-loads" />
      <Card title="All loads">
        <QueryResult query={loads}>
          {(all) => (
            <Table label="Washer loads" columns={['Load', 'Machine', 'Status', 'Started']}>
              {all.map((load) => (
                <tr key={load.id}>
                  <td>
                    <TextLink to={`/washer-loads/${load.id}`}>Load {load.id}</TextLink>
                  </td>
                  <td>{load.machineId}</td>
                  <td>
                    <StatusBadge status={load.status} />
                  </td>
                  <td>{formatTime(load.startedAt)}</td>
                </tr>
              ))}
            </Table>
          )}
        </QueryResult>
      </Card>
      <UnmatchedRecords />
    </Page>
  )
}

function UnmatchedRecords() {
  const records = useQuery(unmatchedRecordsQuery)
  const isSupervisor = useIsSupervisor()
  const [selected, setSelected] = useState<string | null>(null)
  const [toConfirm, setToConfirm] = useState<{ cycleId: string; reason: string } | null>(null)
  const review = useMutation({
    mutationFn: ({ cycleId, reason }: { cycleId: string; reason: string }) =>
      post(`/api/cycle-records/${encodeURIComponent(cycleId)}/review`, { reason }),
    onSuccess: () => setSelected(null),
  })

  return (
    <Card title="Unmatched cycle records">
      <p>
        These records fit no started load, so they moved no sets. If a load is still waiting for
        its record, abort it and wash the sets again. A supervisor marks each record as reviewed.
      </p>
      <ChangeError error={review.error} />
      <QueryResult query={records}>
        {(all) =>
          all.length === 0 ? (
            <p>There are none.</p>
          ) : (
            <Table
              label="Unmatched cycle records"
              columns={['Cycle', 'Cycle started', 'Received', 'Result', 'Review']}
            >
              {all.map((record) => (
                <Fragment key={record.cycleId}>
                  <tr>
                    <td>{record.cycleId}</td>
                    <td>{formatTime(record.cycleStartedAt)}</td>
                    <td>{formatTime(record.receivedAt)}</td>
                    <td>
                      <ResultBadge result={record.result} />
                      {record.faultCode && (
                        <span className="block text-sm">{faultLabel(record.faultCode)}</span>
                      )}
                    </td>
                    <td>
                      {record.review ? (
                        <ReviewText review={record.review} />
                      ) : isSupervisor ? (
                        <Button
                          variant="secondary"
                          aria-label={`Review ${record.cycleId}`}
                          aria-expanded={selected === record.cycleId}
                          onClick={() => setSelected(record.cycleId)}
                        >
                          Review
                        </Button>
                      ) : (
                        <Badge tone="warning">Not reviewed</Badge>
                      )}
                    </td>
                  </tr>
                  {selected === record.cycleId && !record.review && (
                    <tr>
                      <td colSpan={5}>
                        <ReasonForm
                          button="Mark as reviewed"
                          hint="What was the cause? The review moves no sets and cannot be undone."
                          autoFocus
                          isPending={review.isPending}
                          error={review.error}
                          onSubmit={(reason) => setToConfirm({ cycleId: record.cycleId, reason })}
                        />
                      </td>
                    </tr>
                  )}
                </Fragment>
              ))}
            </Table>
          )
        }
      </QueryResult>
      {toConfirm && (
        <ConfirmDialog
          title="Mark this record as reviewed?"
          confirm="Mark as reviewed"
          onConfirm={() => review.mutate(toConfirm)}
          onClose={() => setToConfirm(null)}
        >
          <p>Cycle record {toConfirm.cycleId}. The review moves no sets.</p>
          <p>Reason: {toConfirm.reason}</p>
          <p>This cannot be undone.</p>
        </ConfirmDialog>
      )}
    </Card>
  )
}

function ReviewText({ review }: { review: Review }) {
  return (
    <div className="max-w-64 text-sm wrap-break-word">
      <Badge tone="neutral">Reviewed</Badge>
      <p>Reason: {review.reason}</p>
      <p className="text-muted">
        {review.reviewedBy}, {formatTime(review.reviewedAt)}
      </p>
    </div>
  )
}
