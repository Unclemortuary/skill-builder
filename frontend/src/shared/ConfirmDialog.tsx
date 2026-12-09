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
    <dialog ref={dialog} aria-labelledby={messageId} onClose={onCancel} className="modal">
      <div className="modal-box max-w-sm">
        <div id={messageId} className="space-y-3 break-words">
          {children}
        </div>
        <div className="modal-action">
          <div>
            <Button variant="secondary" onClick={onCancel}>
              Cancel
            </Button>
          </div>
          <div>
            <Button onClick={onConfirm}>{confirmLabel}</Button>
          </div>
        </div>
      </div>
    </dialog>
  )
}
