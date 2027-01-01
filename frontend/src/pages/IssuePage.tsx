import { useMutation, useQuery } from '@tanstack/react-query'
import type { FormEvent } from 'react'
import { useSearchParams } from 'react-router'
import { post } from '../api/client.ts'
import { setPath, setQuery, sterilizerLoadQuery } from '../api/queries.ts'
import type { IssueResult, SetDetails } from '../api/types.ts'
import { ResultBadge, StateBadge } from '../components/badges.tsx'
import { ChangeError, QueryResult } from '../components/errors.tsx'
import { ReadySets } from '../components/ReadySets.tsx'
import { ScanForm } from '../components/ScanForm.tsx'
import { Button, Card, Notice, Page, TextField } from '../components/ui.tsx'
import { fieldError } from '../errorMessages.ts'

export function IssuePage() {
  const [search, setSearch] = useSearchParams()
  const barcode = search.get('barcode')

  return (
    <Page title="Issue to case">
      <ScanForm
        label="Set to issue"
        button="Open"
        onScan={(scanned) => setSearch({ barcode: scanned })}
      />
      {barcode && <Issue key={barcode} barcode={barcode} />}
      <ReadySets />
    </Page>
  )
}

function Issue({ barcode }: { barcode: string }) {
  const set = useQuery(setQuery(barcode))
  const issue = useMutation({
    mutationFn: (request: { caseReference: string; version: number }) =>
      post<IssueResult>(`${setPath(barcode)}/issue`, request),
  })

  return (
    <Card title={`Issue ${barcode}`}>
      <QueryResult query={set}>
        {(details) => (
          <>
            <p className="flex items-center gap-3">
              {details.name} <StateBadge state={details.state} />
            </p>
            <ChangeError error={issue.error} />
            {issue.data && (
              <Notice tone={issue.data.warning ? 'warning' : 'good'}>
                <p className="font-medium">
                  {barcode} was issued to {issue.data.caseReference}.
                </p>
                {issue.data.warning && <p>{issue.data.warning}</p>}
              </Notice>
            )}
            {details.state === 'STORAGE' ? (
              <>
                <IndicatorStatus set={details} />
                <CaseForm
                  isPending={issue.isPending}
                  error={issue.error}
                  onSubmit={(caseReference) =>
                    issue.mutate({ caseReference, version: details.version })
                  }
                />
              </>
            ) : (
              !issue.data && <p>Only a set in storage can be issued.</p>
            )}
          </>
        )}
      </QueryResult>
    </Card>
  )
}

function IndicatorStatus({ set }: { set: SetDetails }) {
  const load = useQuery(sterilizerLoadQuery(String(set.rounds.at(-1)?.sterilizerLoadId)))
  return (
    <QueryResult query={load}>
      {({ id, indicatorResult }) => (
        <div>
          <p>
            Sterilizer load {id}, indicator: <ResultBadge result={indicatorResult} />
          </p>
          {indicatorResult === 'PENDING' && (
            <p>The set can be used, but its load can still be recalled.</p>
          )}
        </div>
      )}
    </QueryResult>
  )
}

function CaseForm({
  isPending,
  error,
  onSubmit,
}: {
  isPending: boolean
  error: Error | null
  onSubmit: (caseReference: string) => void
}) {
  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const value = new FormData(event.currentTarget).get('caseReference')
    onSubmit(String(value).trim().toUpperCase())
  }

  return (
    <form onSubmit={submit} className="space-y-3">
      <TextField
        label="Case reference"
        name="caseReference"
        hint="A fictional reference like CASE-0001. Never enter patient data."
        error={fieldError(error, 'caseReference')}
        required
      />
      <Button type="submit" disabled={isPending}>
        Issue set
      </Button>
    </form>
  )
}
