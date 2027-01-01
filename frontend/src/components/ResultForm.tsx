import { useState, type FormEvent } from 'react'
import type { Result } from '../api/types.ts'
import { RESULT_LABELS } from '../labels.ts'
import { Button, TextField } from './ui.tsx'

/**
 * Records PASS or FAIL. Choosing and saving are two steps, because most results
 * cannot be taken back. Like ReasonForm, it leaves the error to the parent.
 */
export function ResultForm({
  legend,
  options,
  failNeedsReason = false,
  isPending,
  onSubmit,
}: {
  legend: string
  /** What happens after each result. */
  options: Partial<Record<Result, string>>
  failNeedsReason?: boolean
  isPending: boolean
  onSubmit: (result: Result, reason: string | null) => void
}) {
  const [result, setResult] = useState<Result | null>(null)
  const [reason, setReason] = useState('')
  const needsReason = failNeedsReason && result === 'FAIL'

  function submit(event: FormEvent) {
    event.preventDefault()
    if (result) {
      onSubmit(result, needsReason ? reason.trim() : null)
    }
  }

  return (
    <form onSubmit={submit} className="space-y-3">
      <fieldset>
        <legend className="font-medium">{legend}</legend>
        {(Object.keys(options) as Result[]).map((option) => (
          <label key={option} className="flex min-h-11 items-center gap-3">
            <input
              type="radio"
              name="result"
              className="size-5 accent-primary"
              checked={result === option}
              onChange={() => setResult(option)}
              required
            />
            <span>
              <strong>{RESULT_LABELS[option]}</strong> – {options[option]}
            </span>
          </label>
        ))}
      </fieldset>
      {needsReason && (
        <TextField
          label="Reason"
          hint="What was wrong with the set?"
          value={reason}
          onChange={(event) => setReason(event.target.value)}
          required
          maxLength={500}
        />
      )}
      <Button type="submit" disabled={isPending}>
        Save result
      </Button>
    </form>
  )
}
