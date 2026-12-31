import { useMutation } from '@tanstack/react-query'
import { Link, useNavigate } from 'react-router'
import { post } from '../api/client.ts'
import { useIsSupervisor } from '../api/session.ts'
import type { Result, SterilizerLoad } from '../api/types.ts'
import { ChangeError } from './errors.tsx'
import { ReasonForm } from './ReasonForm.tsx'
import { ResultForm } from './ResultForm.tsx'
import { Card } from './ui.tsx'

/** What can still happen to a sterilizer load after its cycle has passed. */
export function IndicatorAndRecall({ load, apiPath }: { load: SterilizerLoad; apiPath: string }) {
  const isSupervisor = useIsSupervisor()
  const navigate = useNavigate()
  const reportPath = `/sterilizer-loads/${load.id}/recall`
  const isRecalled = load.recalledAt !== null

  const recordIndicator = useMutation({
    mutationFn: (result: Result) => post(`${apiPath}/indicator-result`, { result }),
    onSuccess: (_, result) => (result === 'FAIL' ? navigate(reportPath) : undefined),
  })
  const recall = useMutation({
    mutationFn: (reason: string) => post(`${apiPath}/recall`, { reason }),
    onSuccess: () => navigate(reportPath),
  })

  return (
    <>
      {isRecalled && (
        <Card title="This load was recalled">
          <Link to={reportPath} className="font-medium text-teal-900 underline">
            Show the affected sets
          </Link>
        </Card>
      )}
      <ChangeError error={recordIndicator.error ?? recall.error} />
      {load.indicatorResult !== 'FAIL' && (
        <Card title="Biological indicator">
          {isSupervisor ? (
            <ResultForm
              // Without a new form, "Pass" would stay selected after it was saved.
              key={load.indicatorResult}
              legend={
                load.indicatorResult === 'PASS' ? 'Correct the result' : 'Result of the indicator'
              }
              options={indicatorOptions(load)}
              isPending={recordIndicator.isPending}
              onSubmit={(result) => recordIndicator.mutate(result)}
            />
          ) : (
            <p>Only a supervisor can record the indicator result.</p>
          )}
        </Card>
      )}
      {isSupervisor && !isRecalled && (
        <Card title="Recall this load">
          <p>
            For a problem that the indicator does not show. Sets in storage go to quarantine. A
            recall cannot be undone.
          </p>
          <ReasonForm
            button="Recall load"
            hint="For example a cycle result that was typed in wrong."
            isPending={recall.isPending}
            error={recall.error}
            onSubmit={(reason) => recall.mutate(reason)}
          />
        </Card>
      )}
    </>
  )
}

function indicatorOptions(load: SterilizerLoad): Partial<Record<Result, string>> {
  const fail =
    load.recalledAt === null
      ? 'the load is recalled at once. This cannot be undone.'
      : 'the result is recorded. The load is already recalled.'
  if (load.indicatorResult === 'PASS') {
    return { FAIL: fail }
  }
  const pass =
    load.recalledAt === null
      ? 'the sets of this load can be used without a warning.'
      : 'the result is recorded. The load stays recalled.'
  return { PASS: pass, FAIL: fail }
}
