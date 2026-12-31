import { useMutation, useQuery } from '@tanstack/react-query'
import { useParams } from 'react-router'
import { post } from '../api/client.ts'
import { washerLoadQuery } from '../api/queries.ts'
import { StatusBadge } from '../components/badges.tsx'
import { ChangeError, QueryResult } from '../components/errors.tsx'
import { LoadContent } from '../components/LoadContent.tsx'
import { ReasonForm } from '../components/ReasonForm.tsx'
import { Card, Page } from '../components/ui.tsx'
import { formatTime } from '../labels.ts'

export function WasherLoadPage() {
  const { id = '' } = useParams()
  const apiPath = `/api/washer-loads/${id}`
  const load = useQuery(washerLoadQuery(id))
  const abort = useMutation({
    mutationFn: (reason: string) => post(`${apiPath}/abort`, { reason }),
  })

  return (
    <Page title={`Washer load ${id}`}>
      <QueryResult query={load}>
        {(details) => (
          <>
            <p className="flex flex-wrap items-center gap-3">
              Machine {details.machineId} <StatusBadge status={details.status} />
              {details.startedAt && <span>Started {formatTime(details.startedAt)}</span>}
            </p>
            <ChangeError error={abort.error} />
            {details.status === 'STARTED' && (
              <Card title="Waiting for the washer">
                <p>
                  The washer sends its cycle record when it is finished. This page updates by
                  itself. If the record does not come, abort the load. Its sets go back to
                  decontamination.
                </p>
                <ReasonForm
                  button="Abort load"
                  hint="For example a power failure."
                  isPending={abort.isPending}
                  error={abort.error}
                  onSubmit={(reason) => abort.mutate(reason)}
                />
              </Card>
            )}
            <LoadContent
              load={details}
              apiPath={apiPath}
              scanHint="Only sets in decontamination can be added."
            />
          </>
        )}
      </QueryResult>
    </Page>
  )
}
