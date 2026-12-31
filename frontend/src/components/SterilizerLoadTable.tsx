import { Link } from 'react-router'
import type { SterilizerLoad } from '../api/types.ts'
import { formatTime } from '../labels.ts'
import { IndicatorBadge, StatusBadge } from './badges.tsx'
import { Table } from './ui.tsx'

export function SterilizerLoadTable({ label, loads }: { label: string; loads: SterilizerLoad[] }) {
  return (
    <Table label={label} columns={['Load', 'Machine', 'Cycle', 'Indicator', 'Started', 'Recall']}>
      {loads.map((load) => (
        <tr key={load.id}>
          <td>
            <Link to={`/sterilizer-loads/${load.id}`}>Load {load.id}</Link>
          </td>
          <td>{load.machineId}</td>
          <td>
            <StatusBadge status={load.status} />
          </td>
          <td>
            <IndicatorBadge result={load.indicatorResult} />
          </td>
          <td>{formatTime(load.startedAt)}</td>
          <td>
            {load.recalledAt ? (
              <Link to={`/sterilizer-loads/${load.id}/recall`}>Affected sets</Link>
            ) : (
              '–'
            )}
          </td>
        </tr>
      ))}
    </Table>
  )
}
