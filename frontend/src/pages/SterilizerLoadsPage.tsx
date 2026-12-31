import { useQuery } from '@tanstack/react-query'
import { sterilizerLoadsQuery } from '../api/queries.ts'
import { QueryResult } from '../components/errors.tsx'
import { NewLoadForm } from '../components/NewLoadForm.tsx'
import { SterilizerLoadTable } from '../components/SterilizerLoadTable.tsx'
import { Card, Page } from '../components/ui.tsx'

export function SterilizerLoadsPage() {
  const loads = useQuery(sterilizerLoadsQuery)

  return (
    <Page title="Sterilizer loads">
      <NewLoadForm
        machineType="STERILIZER"
        apiPath="/api/sterilizer-loads"
        pagePath="/sterilizer-loads"
      />
      <Card title="All loads">
        <QueryResult query={loads}>
          {(all) => <SterilizerLoadTable label="Sterilizer loads" loads={all} />}
        </QueryResult>
      </Card>
    </Page>
  )
}
