import type { SterilizerLoad } from '../api/types.ts'
import { formatTime } from '../labels.ts'
import { ResultBadge, StatusBadge } from './badges.tsx'
import { Table, TextLink } from './ui.tsx'

export function SterilizerLoadTable({ label, loads }: { label: string; loads: SterilizerLoad[] }) {
  return (
    <Table label={label} columns={['Load', 'Machine', 'Cycle', 'Indicator', 'Started', 'Recall']}>
      {loads.map((load) => (
        <tr key={load.id}>
          <td>
            <TextLink to={`/sterilizer-loads/${load.id}`}>Load {load.id}</TextLink>
          </td>
          <td>{load.machineId}</td>
          <td>
            <StatusBadge status={load.status} />
          </td>
          <td>
            <ResultBadge result={load.indicatorResult} />
          </td>
          <td>{formatTime(load.startedAt)}</td>
          <td>
            {load.recalledAt ? (
              <TextLink to={`/sterilizer-loads/${load.id}/recall`}>Affected sets</TextLink>
            ) : (
              '–'
            )}
          </td>
        </tr>
      ))}
    </Table>
  )
}
