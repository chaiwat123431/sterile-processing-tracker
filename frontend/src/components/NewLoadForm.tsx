import { useMutation, useQuery } from '@tanstack/react-query'
import type { FormEvent } from 'react'
import { useNavigate } from 'react-router'
import { post } from '../api/client.ts'
import { machinesQuery } from '../api/queries.ts'
import type { Load, MachineType } from '../api/types.ts'
import { ChangeError, QueryResult } from './errors.tsx'
import { Button, Card, SelectField } from './ui.tsx'

export function NewLoadForm({
  machineType,
  apiPath,
  pagePath,
}: {
  machineType: MachineType
  apiPath: string
  pagePath: string
}) {
  const navigate = useNavigate()
  const machines = useQuery(machinesQuery)
  const create = useMutation({
    mutationFn: (machineId: string) => post<Load>(apiPath, { machineId }),
    onSuccess: (load) => navigate(`${pagePath}/${load.id}`),
  })

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    create.mutate(String(new FormData(event.currentTarget).get('machineId')))
  }

  return (
    <Card title="New load">
      <QueryResult query={machines}>
        {(all) => (
          <form onSubmit={submit} className="flex flex-wrap items-end gap-3">
            <SelectField label="Machine" name="machineId" required>
              {all
                .filter((machine) => machine.type === machineType)
                .map((machine) => (
                  <option key={machine.id}>{machine.id}</option>
                ))}
            </SelectField>
            <Button type="submit" disabled={create.isPending}>
              Create load
            </Button>
          </form>
        )}
      </QueryResult>
      <ChangeError error={create.error} />
    </Card>
  )
}
