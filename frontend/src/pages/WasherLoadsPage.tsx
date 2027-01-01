import { useQuery } from '@tanstack/react-query'
import { unmatchedRecordsQuery, washerLoadsQuery } from '../api/queries.ts'
import { ResultBadge, StatusBadge } from '../components/badges.tsx'
import { QueryResult } from '../components/errors.tsx'
import { NewLoadForm } from '../components/NewLoadForm.tsx'
import { Card, Page, Table, TextLink } from '../components/ui.tsx'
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
  return (
    <Card title="Unmatched cycle records">
      <p>
        These records fit no started load, so they moved no sets. If a load is still waiting for
        its record, abort it and wash the sets again.
      </p>
      <QueryResult query={records}>
        {(all) =>
          all.length === 0 ? (
            <p>There are none.</p>
          ) : (
            <Table
              label="Unmatched cycle records"
              columns={['Cycle', 'Cycle started', 'Received', 'Result', 'Fault']}
            >
              {all.map((record) => (
                <tr key={record.cycleId}>
                  <td>{record.cycleId}</td>
                  <td>{formatTime(record.cycleStartedAt)}</td>
                  <td>{formatTime(record.receivedAt)}</td>
                  <td>
                    <ResultBadge result={record.result} />
                  </td>
                  <td>{record.faultCode ? faultLabel(record.faultCode) : '–'}</td>
                </tr>
              ))}
            </Table>
          )
        }
      </QueryResult>
    </Card>
  )
}
