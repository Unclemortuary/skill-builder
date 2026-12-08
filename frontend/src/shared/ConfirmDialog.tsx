import { useEffect, useId, useRef, type ReactNode } from 'react'
import { Button } from './Button'

type Props = {
  /** What the user is asked to confirm. */
  children: ReactNode
  confirmLabel: string
  onConfirm: () => void
  /** Called by the Cancel button and by the Escape key. */
  onCancel: () => void
}

/** Asks before going on, over the rest of the page. Open for as long as it is rendered. */
export function ConfirmDialog({ children, confirmLabel, onConfirm, onCancel }: Props) {
  const dialog = useRef<HTMLDialogElement>(null)
  const messageId = useId()

  useEffect(() => dialog.current?.showModal(), [])

  return (
    <dialog
      ref={dialog}
      aria-labelledby={messageId}
      onClose={onCancel}
      className="m-auto w-[calc(100%-3rem)] max-w-sm rounded-md border border-san-marino-200 bg-white p-6 text-san-marino-950 backdrop:bg-san-marino-950/40"
    >
      <div id={messageId} className="space-y-3 break-words">
        {children}
      </div>
      <div className="mt-6 flex justify-end gap-2">
        <div>
          <Button variant="secondary" onClick={onCancel}>
            Cancel
          </Button>
        </div>
        <div>
          <Button onClick={onConfirm}>{confirmLabel}</Button>
        </div>
      </div>
    </dialog>
  )
}
