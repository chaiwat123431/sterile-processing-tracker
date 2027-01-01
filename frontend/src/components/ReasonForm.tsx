import type { FormEvent } from 'react'
import { fieldError } from '../errorMessages.ts'
import { Button, TextField } from './ui.tsx'

/**
 * A change that is only allowed with a reason. The parent shows the error, because this
 * form can disappear when the latest data is loaded after a conflict.
 */
export function ReasonForm({
  button,
  hint,
  autoFocus,
  isPending,
  error,
  onSubmit,
}: {
  button: string
  hint: string
  autoFocus?: boolean
  isPending: boolean
  error: Error | null
  onSubmit: (reason: string) => void
}) {
  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    onSubmit(String(new FormData(event.currentTarget).get('reason')).trim())
  }

  return (
    <form onSubmit={submit} className="space-y-3">
      <TextField
        label="Reason"
        name="reason"
        hint={hint}
        autoFocus={autoFocus}
        error={fieldError(error, 'reason')}
        required
        maxLength={500}
      />
      <Button type="submit" variant="secondary" disabled={isPending}>
        {button}
      </Button>
    </form>
  )
}
