import { useEffect, useId, useRef, type ReactNode } from 'react'
import { Button } from './ui.tsx'

/** Asks before a change that cannot be undone. The browser keeps the focus inside. */
export function ConfirmDialog({
  title,
  confirm,
  onConfirm,
  onClose,
  children,
}: {
  title: string
  confirm: string
  onConfirm: () => void
  /** Also called after confirming and when Escape is pressed. */
  onClose: () => void
  children: ReactNode
}) {
  const id = useId()
  const dialog = useRef<HTMLDialogElement>(null)
  const cancel = useRef<HTMLButtonElement>(null)

  useEffect(() => {
    if (!dialog.current?.open) {
      dialog.current?.showModal()
    }
    // A scanner or a quick Enter must not confirm by accident.
    cancel.current?.focus()
  }, [])

  return (
    <dialog
      ref={dialog}
      aria-labelledby={`${id}-title`}
      aria-describedby={`${id}-text`}
      onClose={onClose}
      className="m-auto w-full max-w-lg space-y-4 rounded-lg bg-white p-6 text-ink backdrop:bg-ink/60"
    >
      <h2 id={`${id}-title`} className="text-xl font-semibold">
        {title}
      </h2>
      <div id={`${id}-text`} className="space-y-2 wrap-break-word">
        {children}
      </div>
      <div className="flex flex-wrap justify-end gap-3">
        <Button ref={cancel} variant="secondary" onClick={() => dialog.current?.close()}>
          Cancel
        </Button>
        <Button
          variant="danger"
          onClick={() => {
            // Closing first gives the focus back to the page.
            dialog.current?.close()
            onConfirm()
          }}
        >
          {confirm}
        </Button>
      </div>
    </dialog>
  )
}
