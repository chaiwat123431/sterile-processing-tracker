import { useMutation } from '@tanstack/react-query'
import { useState } from 'react'
import { Link } from 'react-router'
import { post, remove } from '../api/client.ts'
import type { Load, WithSets } from '../api/types.ts'
import { describeChangeError } from '../errorMessages.ts'
import { StateBadge } from './badges.tsx'
import { ChangeError, ErrorBox } from './errors.tsx'
import { ScanForm } from './ScanForm.tsx'
import { Button, Card, Table } from './ui.tsx'

interface FailedScan {
  barcode: string
  message: string
}

function without(failed: FailedScan[], barcode: string): FailedScan[] {
  return failed.filter((scan) => scan.barcode !== barcode)
}

/** The sets of a washer or sterilizer load. An open load can be changed and started. */
export function LoadContent({
  load,
  apiPath,
  scanHint,
}: {
  load: WithSets<Load>
  apiPath: string
  scanHint: string
}) {
  const [failedScans, setFailedScans] = useState<FailedScan[]>([])
  const scan = useMutation({
    mutationFn: (barcode: string) => post(`${apiPath}/sets`, { barcode }),
    // One after the other: two scans at the same moment would conflict on the load version.
    scope: { id: apiPath },
    onSuccess: (_, barcode) => setFailedScans((failed) => without(failed, barcode)),
    // A list, because a later good scan must not hide an earlier failed one.
    onError: (error, barcode) =>
      setFailedScans((failed) => [
        ...without(failed, barcode),
        { barcode, message: describeChangeError(error) },
      ]),
  })
  const takeOut = useMutation({
    mutationFn: (barcode: string) => remove(`${apiPath}/sets/${encodeURIComponent(barcode)}`),
  })
  const start = useMutation({
    mutationFn: () => post(`${apiPath}/start`, { version: load.version }),
  })

  const isOpen = load.status === 'OPEN'
  const isBusy = scan.isPending || takeOut.isPending || start.isPending

  return (
    <Card title={`Sets in this load (${load.sets.length})`}>
      {isOpen && (
        <>
          <p>{scanHint}</p>
          <ScanForm label="Set barcode" button="Add set" onScan={(barcode) => scan.mutate(barcode)} />
          {failedScans.length > 0 && (
            <ErrorBox>
              <p className="font-medium">Not added to the load:</p>
              <ul className="list-disc pl-5">
                {failedScans.map((failed) => (
                  <li key={failed.barcode}>
                    {failed.barcode}: {failed.message}
                  </li>
                ))}
              </ul>
              <div className="pt-2">
                <Button variant="secondary" onClick={() => setFailedScans([])}>
                  Clear messages
                </Button>
              </div>
            </ErrorBox>
          )}
        </>
      )}
      {load.sets.length > 0 && (
        <Table
          label="Sets in this load"
          columns={isOpen ? ['Barcode', 'Name', 'Now in', 'Action'] : ['Barcode', 'Name', 'Now in']}
        >
          {load.sets.map((set) => (
            <tr key={set.barcode}>
              <td>
                <Link to={`/sets/${set.barcode}`}>{set.barcode}</Link>
              </td>
              <td>{set.name}</td>
              <td>
                <StateBadge state={set.state} />
              </td>
              {isOpen && (
                <td>
                  <Button
                    variant="secondary"
                    aria-label={`Remove ${set.barcode}`}
                    disabled={isBusy}
                    onClick={() => takeOut.mutate(set.barcode)}
                  >
                    Remove
                  </Button>
                </td>
              )}
            </tr>
          ))}
        </Table>
      )}
      <ChangeError error={takeOut.error ?? start.error} />
      {isOpen && (
        <Button disabled={isBusy || load.sets.length === 0} onClick={() => start.mutate()}>
          Start load
        </Button>
      )}
    </Card>
  )
}
