import { useQuery } from '@tanstack/react-query'
import { sterilizerLoadsQuery } from '../api/queries.ts'
import type { SterilizerLoad } from '../api/types.ts'
import { QueryResult } from '../components/errors.tsx'
import { SterilizerLoadTable } from '../components/SterilizerLoadTable.tsx'
import { Card, Page } from '../components/ui.tsx'

export function RecallsPage() {
  const loads = useQuery(sterilizerLoadsQuery)

  return (
    <Page title="Indicators and recalls">
      <QueryResult query={loads}>
        {(all) => (
          <>
            <Card title="Waiting for an indicator result">
              <p>Open a load to record its result.</p>
              <LoadsOrNone
                label="Loads waiting for an indicator result"
                loads={all.filter((load) => load.indicatorResult === 'PENDING')}
              />
            </Card>
            <Card title="Recalled loads">
              <LoadsOrNone
                label="Recalled loads"
                loads={all.filter((load) => load.recalledAt !== null)}
              />
            </Card>
          </>
        )}
      </QueryResult>
    </Page>
  )
}

function LoadsOrNone({ label, loads }: { label: string; loads: SterilizerLoad[] }) {
  return loads.length === 0 ? <p>There are none.</p> : <SterilizerLoadTable label={label} loads={loads} />
}
