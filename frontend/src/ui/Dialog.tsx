import { useEffect, useId, useRef, useState, type ReactNode } from 'react'
import { Button } from './Button'
import s from './Dialog.module.css'
import { errorMessage } from './format'

/** Modal on the native <dialog> (focus trap, Esc to close). Put buttons in `actions`. */
export function Dialog({
  open,
  title,
  onClose,
  actions,
  children,
}: {
  open: boolean
  title: string
  onClose: () => void
  actions?: ReactNode
  children?: ReactNode
}) {
  const ref = useRef<HTMLDialogElement>(null)
  const titleId = useId()

  useEffect(() => {
    const dialog = ref.current
    if (!dialog) return
    if (open && !dialog.open) dialog.showModal()
    if (!open && dialog.open) dialog.close()
  }, [open])

  return (
    <dialog
      ref={ref}
      className={s.dialog}
      aria-labelledby={titleId}
      // Esc asks the parent to close instead of closing natively, so `open` stays the source of truth.
      onCancel={(e) => {
        e.preventDefault()
        onClose()
      }}
      onClose={onClose}
    >
      {open && (
        <div className={s.body}>
          <h2 id={titleId} className={s.title}>
            {title}
          </h2>
          {children}
          {actions && <div className={s.actions}>{actions}</div>}
        </div>
      )}
    </dialog>
  )
}

/**
 * "Are you sure?" dialog. Runs `onConfirm`, then calls `onClose`; if it throws, the dialog stays open
 * and shows the error so nothing is lost silently.
 */
export function ConfirmDialog({
  open,
  title,
  children,
  confirmLabel,
  danger = false,
  onConfirm,
  onClose,
}: {
  open: boolean
  title: string
  children?: ReactNode
  confirmLabel: string
  danger?: boolean
  onConfirm: () => unknown
  onClose: () => void
}) {
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<Error | null>(null)

  const close = () => {
    if (busy) return
    setError(null)
    onClose()
  }

  const confirm = async () => {
    setBusy(true)
    setError(null)
    try {
      await onConfirm()
      setBusy(false)
      onClose()
    } catch (err) {
      setBusy(false)
      setError(err instanceof Error ? err : new Error(String(err)))
    }
  }

  return (
    <Dialog
      open={open}
      title={title}
      onClose={close}
      actions={
        <>
          <Button variant="ghost" onClick={close} disabled={busy}>
            Cancel
          </Button>
          <Button variant={danger ? 'danger' : 'primary'} onClick={confirm} busy={busy}>
            {confirmLabel}
          </Button>
        </>
      }
    >
      {children && <p>{children}</p>}
      {error && (
        <p className={s.error} role="alert">
          {errorMessage(error)}
        </p>
      )}
    </Dialog>
  )
}
