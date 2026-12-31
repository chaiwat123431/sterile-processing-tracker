import { useState, type FormEvent } from 'react'
import { Button, TextField } from './ui.tsx'

/** A USB scanner types the barcode and presses Enter, so a normal form is enough. */
export function ScanForm({
  label,
  button,
  onScan,
}: {
  label: string
  button: string
  onScan: (barcode: string) => void
}) {
  const [text, setText] = useState('')

  function submit(event: FormEvent) {
    event.preventDefault()
    const barcode = text.trim().toUpperCase()
    if (barcode) {
      onScan(barcode)
      // Empty at once, so the next scan does not wait for the server.
      setText('')
    }
  }

  return (
    <form onSubmit={submit} className="flex flex-wrap items-start gap-x-3">
      <TextField
        label={label}
        hint="Scan the barcode, or type it and press Enter."
        value={text}
        onChange={(event) => setText(event.target.value)}
        autoFocus
      />
      <div className="pt-7">
        <Button type="submit">{button}</Button>
      </div>
    </form>
  )
}
