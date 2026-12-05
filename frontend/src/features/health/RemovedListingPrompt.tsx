import { useId, useState } from 'react'
import { Link } from 'react-router'
import { formatThb } from '../../domain/pricing'
import type { WatchedItem } from '../../domain/types'
import { Button, ConfirmDialog, errorMessage, PlatformBadge, RelativeTime } from '../../ui'
import s from './Health.module.css'

/** Asks what to do with a listing the shop removed: delete it, or keep watching in case it returns. */
export function RemovedListingPrompt({
  item,
  onKeep,
  onDelete,
}: {
  item: WatchedItem
  onKeep: () => Promise<unknown>
  onDelete: () => Promise<unknown>
}) {
  const headingId = useId()
  const [confirming, setConfirming] = useState(false)
  const [keeping, setKeeping] = useState(false)
  const [error, setError] = useState<Error | null>(null)

  const keep = async () => {
    setKeeping(true)
    setError(null)
    try {
      await onKeep()
    } catch (err) {
      setKeeping(false)
      setError(err instanceof Error ? err : new Error(String(err)))
    }
  }

  return (
    <section className={s.prompt} aria-labelledby={headingId}>
      <h2 id={headingId} className={s.promptTitle}>
        This listing seems to be gone — delete it or keep watching?
      </h2>
      <div className={s.promptItem}>
        <PlatformBadge platform={item.platform} />
        <Link to={`/items/${item.id}`} className={s.title}>
          {item.title}
        </Link>
      </div>
      <p className={s.faint}>
        Last seen <RelativeTime value={item.lastSuccessAt} />
        {item.currentPrice !== null && ` at ${formatThb(item.currentPrice)}`}. Keep it if you think the shop will relist
        it.
      </p>
      <div className={s.promptActions}>
        <Button variant="danger" onClick={() => setConfirming(true)} disabled={keeping}>
          Delete
        </Button>
        <Button onClick={keep} busy={keeping}>
          Keep watching
        </Button>
      </div>
      {error && (
        <p className={s.error} role="alert">
          {errorMessage(error)}
        </p>
      )}
      <ConfirmDialog
        open={confirming}
        title={`Delete "${item.title}"?`}
        confirmLabel="Delete item"
        danger
        onConfirm={onDelete}
        onClose={() => setConfirming(false)}
      >
        Its price history and alert rules are deleted too. This can't be undone.
      </ConfirmDialog>
    </section>
  )
}
