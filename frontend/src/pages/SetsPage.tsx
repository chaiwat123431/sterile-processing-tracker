import { useMutation, useQuery } from '@tanstack/react-query'
import { useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router'
import { post } from '../api/client.ts'
import { setsQuery } from '../api/queries.ts'
import { useIsSupervisor } from '../api/session.ts'
import type { SetDetails, SetState } from '../api/types.ts'
import { StateBadge } from '../components/badges.tsx'
import { ChangeError, QueryResult } from '../components/errors.tsx'
import { ScanForm } from '../components/ScanForm.tsx'
import {
  Button,
  Card,
  Notice,
  Page,
  SelectField,
  Table,
  TextField,
  TextLink,
} from '../components/ui.tsx'
import { fieldError } from '../errorMessages.ts'
import { STATE_LABELS } from '../labels.ts'

export function SetsPage() {
  const navigate = useNavigate()
  const isSupervisor = useIsSupervisor()
  const sets = useQuery(setsQuery)
  const [state, setState] = useState<SetState | ''>('')

  return (
    <Page title="Instrument sets">
      <ScanForm
        label="Find a set"
        button="Open"
        onScan={(barcode) => navigate(`/sets/${encodeURIComponent(barcode)}`)}
      />
      <Card title="All sets">
        <SelectField
          label="Show"
          value={state}
          onChange={(event) => setState(event.target.value as SetState | '')}
        >
          <option value="">All states</option>
          {Object.entries(STATE_LABELS).map(([value, label]) => (
            <option key={value} value={value}>
              {label}
            </option>
          ))}
        </SelectField>
        <QueryResult query={sets}>
          {(all) => {
            const shown = all.filter((set) => !state || set.state === state)
            return shown.length === 0 ? (
              <p>No sets to show.</p>
            ) : (
              <Table label="Instrument sets" columns={['Barcode', 'Name', 'State']}>
                {shown.map((set) => (
                  <tr key={set.barcode}>
                    <td>
                      <TextLink to={`/sets/${set.barcode}`}>{set.barcode}</TextLink>
                    </td>
                    <td>{set.name}</td>
                    <td>
                      <StateBadge state={set.state} />
                    </td>
                  </tr>
                ))}
              </Table>
            )
          }}
        </QueryResult>
      </Card>
      {isSupervisor && <RegisterSet />}
    </Page>
  )
}

function RegisterSet() {
  const register = useMutation({
    mutationFn: (set: { barcode: string; name: string }) => post<SetDetails>('/api/sets', set),
  })

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = event.currentTarget
    const values = new FormData(form)
    register.mutate(
      {
        barcode: String(values.get('barcode')).trim().toUpperCase(),
        name: String(values.get('name')).trim(),
      },
      { onSuccess: () => form.reset() },
    )
  }

  return (
    <Card title="Register a set">
      <form onSubmit={submit} className="space-y-3">
        <TextField
          label="Barcode"
          name="barcode"
          hint="Capital letters, digits and hyphens."
          error={fieldError(register.error, 'barcode')}
          required
        />
        <TextField
          label="Name"
          name="name"
          error={fieldError(register.error, 'name')}
          required
          maxLength={100}
        />
        <ChangeError error={register.error} />
        {register.data && <Notice tone="good">{register.data.barcode} was registered.</Notice>}
        <Button type="submit" disabled={register.isPending}>
          Register set
        </Button>
      </form>
    </Card>
  )
}
