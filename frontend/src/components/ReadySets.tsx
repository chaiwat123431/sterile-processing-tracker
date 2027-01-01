import { useQuery } from '@tanstack/react-query'
import { setQuery, setsQuery, sterilizerLoadsQuery } from '../api/queries.ts'
import { ResultBadge } from './badges.tsx'
import { QueryResult } from './errors.tsx'
import { Card, Table, TextLink } from './ui.tsx'

/** The sets in storage. Each link opens the form to issue the set. */
export function ReadySets() {
  const sets = useQuery(setsQuery)
  return (
    <Card title="Ready to be issued">
      <QueryResult query={sets}>
        {(all) => {
          const ready = all.filter((set) => set.state === 'STORAGE')
          return ready.length === 0 ? (
            <p>No sets are ready to be issued.</p>
          ) : (
            <Table label="Sets ready to be issued" columns={['Barcode', 'Name', 'Indicator']}>
              {ready.map((set) => (
                <tr key={set.barcode}>
                  <td>
                    <TextLink to={`?barcode=${encodeURIComponent(set.barcode)}`}>
                      {set.barcode}
                    </TextLink>
                  </td>
                  <td>{set.name}</td>
                  <td>
                    <Indicator barcode={set.barcode} />
                  </td>
                </tr>
              ))}
            </Table>
          )
        }}
      </QueryResult>
    </Card>
  )
}

/** The list of sets does not name the load, so it is read from the set itself. */
function Indicator({ barcode }: { barcode: string }) {
  const set = useQuery(setQuery(barcode))
  const loads = useQuery(sterilizerLoadsQuery)
  if (set.isPending || loads.isPending) {
    return '…'
  }
  const loadId = set.data?.rounds.at(-1)?.sterilizerLoadId
  const result = loads.data?.find((load) => load.id === loadId)?.indicatorResult
  if (!result) {
    return 'Could not be loaded'
  }
  return (
    <>
      <ResultBadge result={result} />
      {result === 'PENDING' && (
        <span className="block text-sm">Warning: load {loadId} can still be recalled.</span>
      )}
    </>
  )
}
