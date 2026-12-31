import { useMutation, useQuery } from '@tanstack/react-query'
import { useParams } from 'react-router'
import { post } from '../api/client.ts'
import { sterilizerLoadQuery } from '../api/queries.ts'
import type { Result } from '../api/types.ts'
import { IndicatorBadge, StatusBadge } from '../components/badges.tsx'
import { ChangeError, QueryResult } from '../components/errors.tsx'
import { IndicatorAndRecall } from '../components/IndicatorAndRecall.tsx'
import { LoadContent } from '../components/LoadContent.tsx'
import { ResultForm } from '../components/ResultForm.tsx'
import { Badge, Card, Page } from '../components/ui.tsx'
import { formatTime } from '../labels.ts'

export function SterilizerLoadPage() {
  const { id = '' } = useParams()
  const apiPath = `/api/sterilizer-loads/${id}`
  const load = useQuery(sterilizerLoadQuery(id))
  const recordCycle = useMutation({
    mutationFn: (result: Result) => post(`${apiPath}/cycle-result`, { result }),
  })

  return (
    <Page title={`Sterilizer load ${id}`}>
      <QueryResult query={load}>
        {(details) => (
          <>
            <p className="flex flex-wrap items-center gap-3">
              Machine {details.machineId}
              <span>
                Cycle: <StatusBadge status={details.status} />
              </span>
              <span>
                Indicator: <IndicatorBadge result={details.indicatorResult} />
              </span>
              {details.recalledAt && <Badge tone="bad">Recalled</Badge>}
              {details.startedAt && <span>Started {formatTime(details.startedAt)}</span>}
            </p>
            <ChangeError error={recordCycle.error} />
            {details.status === 'STARTED' && (
              <Card title="Cycle result">
                <ResultForm
                  legend="How did the sterilizer cycle end?"
                  options={{
                    PASS: 'the sets go to storage. The indicator result can follow later.',
                    FAIL: 'the sets go back to decontamination. Also for a cycle that did not finish.',
                  }}
                  isPending={recordCycle.isPending}
                  onSubmit={(result) => recordCycle.mutate(result)}
                />
              </Card>
            )}
            {details.status === 'PASSED' && <IndicatorAndRecall load={details} apiPath={apiPath} />}
            <LoadContent
              load={details}
              apiPath={apiPath}
              scanHint="Only sets that passed inspection can be added."
            />
          </>
        )}
      </QueryResult>
    </Page>
  )
}
