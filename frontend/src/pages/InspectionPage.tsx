import { useMutation, useQuery } from '@tanstack/react-query'
import { useSearchParams } from 'react-router'
import { post } from '../api/client.ts'
import { setPath, setQuery, setsQuery } from '../api/queries.ts'
import type { Result, SetDetails } from '../api/types.ts'
import { StateBadge } from '../components/badges.tsx'
import { ChangeError, QueryResult } from '../components/errors.tsx'
import { ResultForm } from '../components/ResultForm.tsx'
import { ScanForm } from '../components/ScanForm.tsx'
import { Badge, Card, Notice, Page, Table, TextLink } from '../components/ui.tsx'

export function InspectionPage() {
  const [search, setSearch] = useSearchParams()
  const barcode = search.get('barcode')
  const sets = useQuery(setsQuery)

  return (
    <Page title="Inspection">
      <ScanForm
        label="Set to inspect"
        button="Open"
        onScan={(scanned) => setSearch({ barcode: scanned })}
      />
      {/* The key gives every set an empty form. */}
      {barcode && <Inspection key={barcode} barcode={barcode} />}
      <Card title="Sets in inspection">
        <QueryResult query={sets}>
          {(all) => {
            const waiting = all.filter((set) => set.state === 'INSPECTION')
            return waiting.length === 0 ? (
              <p>There are none.</p>
            ) : (
              <Table label="Sets in inspection" columns={['Barcode', 'Name', 'Inspection']}>
                {waiting.map((set) => (
                  <tr key={set.barcode}>
                    <td>
                      <TextLink to={`?barcode=${encodeURIComponent(set.barcode)}`}>{set.barcode}</TextLink>
                    </td>
                    <td>{set.name}</td>
                    <td>
                      <InspectionStatus barcode={set.barcode} />
                    </td>
                  </tr>
                ))}
              </Table>
            )
          }}
        </QueryResult>
      </Card>
    </Page>
  )
}

/** The list of sets has no rounds, so the result is read from the set itself. */
function InspectionStatus({ barcode }: { barcode: string }) {
  const set = useQuery(setQuery(barcode))
  if (!set.data) {
    return '…'
  }
  return hasPassed(set.data) ? (
    <Badge tone="good">Passed</Badge>
  ) : (
    <Badge tone="neutral">To do</Badge>
  )
}

function Inspection({ barcode }: { barcode: string }) {
  const set = useQuery(setQuery(barcode))
  const inspect = useMutation({
    mutationFn: (inspection: { result: Result; reason: string | null; version: number }) =>
      post(`${setPath(barcode)}/inspection`, inspection),
  })

  return (
    <Card title={`Inspect ${barcode}`}>
      <QueryResult query={set}>
        {(details) => {
          const passed = hasPassed(details)
          return (
            <>
              <p className="flex items-center gap-3">
                {details.name} <StateBadge state={details.state} />
              </p>
              <ChangeError error={inspect.error} />
              {inspect.isSuccess && (
                <Notice tone={inspect.variables.result === 'PASS' ? 'good' : 'warning'}>
                  {inspect.variables.result === 'PASS'
                    ? 'Passed. The set can go into a sterilizer load.'
                    : 'Failed. The set is back in decontamination.'}
                </Notice>
              )}
              {details.state === 'INSPECTION' && currentRound(details)?.sterilizerLoadId == null ? (
                <ResultForm
                  // Without a new form, "Passed" would stay selected after it was saved.
                  key={String(passed)}
                  legend={passed ? 'Correct the result' : 'Result of the inspection'}
                  options={
                    passed
                      ? { FAIL: 'the set goes back to decontamination.' }
                      : {
                          PASS: 'the set is clean, complete and works.',
                          FAIL: 'the set goes back to decontamination.',
                        }
                  }
                  failNeedsReason
                  isPending={inspect.isPending}
                  onSubmit={(result, reason) =>
                    inspect.mutate({ result, reason, version: details.version })
                  }
                />
              ) : (
                <p>
                  {details.state === 'INSPECTION'
                    ? 'This set passed and is already in a sterilizer load.'
                    : 'This set is not in inspection.'}
                </p>
              )}
            </>
          )
        }}
      </QueryResult>
    </Card>
  )
}

function currentRound(set: SetDetails) {
  return set.rounds.at(-1)
}

function hasPassed(set: SetDetails): boolean {
  return currentRound(set)?.inspectionResult === 'PASS'
}
