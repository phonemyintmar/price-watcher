import { useState, type FormEvent } from 'react'
import { useApi } from '../../api/hooks'
import { formatThb } from '../../domain/pricing'
import type { WatchedItem } from '../../domain/types'
import { Button, NumberField, errorMessage } from '../../ui'
import { parseTarget } from './items'
import s from './Items.module.css'

/** "How far from target", e.g. "฿390 to go (6%)" or "At target". */
export function TargetDistance({ item }: { item: WatchedItem }) {
  const { currentPrice, targetPrice } = item
  if (targetPrice === null) return <span className={s.faint}>No target</span>
  if (currentPrice === null) return <span>Target {formatThb(targetPrice)}</span>
  const gap = currentPrice - targetPrice
  return (
    <span>
      Target {formatThb(targetPrice)} ·{' '}
      {gap <= 0 ? (
        <strong className={s.reached}>{gap === 0 ? 'At target' : `${formatThb(-gap)} under`}</strong>
      ) : (
        <strong>
          {formatThb(gap)} to go ({Math.round((gap / targetPrice) * 100)}%)
        </strong>
      )}
    </span>
  )
}

/** Target price with an inline editor. */
export function TargetPriceEditor({ item, onSaved }: { item: WatchedItem; onSaved: (item: WatchedItem) => void }) {
  const api = useApi()
  const [editing, setEditing] = useState(false)
  const [text, setText] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  const start = () => {
    setText(item.targetPrice === null ? '' : String(item.targetPrice))
    setError(null)
    setEditing(true)
  }

  const save = async (e: FormEvent) => {
    e.preventDefault()
    const parsed = parseTarget(text)
    if (parsed.error) return setError(parsed.error)
    setBusy(true)
    try {
      onSaved(await api.updateItem(item.id, { targetPrice: parsed.value }))
      setEditing(false)
    } catch (err) {
      setError(errorMessage(err instanceof Error ? err : new Error(String(err))))
    } finally {
      setBusy(false)
    }
  }

  if (!editing) {
    return (
      <div className={s.target}>
        <TargetDistance item={item} />
        <Button size="sm" variant="ghost" onClick={start}>
          {item.targetPrice === null ? 'Set target' : 'Edit target'}
        </Button>
      </div>
    )
  }
  return (
    <form className={s.targetForm} onSubmit={save} noValidate>
      <NumberField
        label="Target price"
        prefix="฿"
        min={0}
        step="any"
        value={text}
        onChange={(e) => setText(e.target.value)}
        error={error}
        hint="Leave empty for no target."
        autoFocus
      />
      <Button type="submit" size="sm" variant="primary" busy={busy}>
        Save
      </Button>
      <Button size="sm" variant="ghost" onClick={() => setEditing(false)} disabled={busy}>
        Cancel
      </Button>
    </form>
  )
}
