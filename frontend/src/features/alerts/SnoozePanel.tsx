import { useState, type FormEvent } from 'react'
import { useApi } from '../../api/hooks'
import { MAX_SNOOZE_DAYS } from '../../domain/alerts'
import type { WatchedItem } from '../../domain/types'
import { Button, NumberField, Panel, errorMessage } from '../../ui'
import s from './Alerts.module.css'
import { activeSnooze, formatSnoozeUntil } from './snooze'

const PRESET_DAYS = [1, 3, 7]

/** Snooze for N days, mute indefinitely, or unmute (which clears both). */
export function SnoozePanel({ item, onChange }: { item: WatchedItem; onChange: (item: WatchedItem) => void }) {
  const api = useApi()
  const [busy, setBusy] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [custom, setCustom] = useState('')
  const [customError, setCustomError] = useState<string | null>(null)
  const until = activeSnooze(item)

  const run = async (key: string, action: () => Promise<WatchedItem>) => {
    setBusy(key)
    setError(null)
    try {
      onChange(await action())
    } catch (err) {
      setError(errorMessage(err instanceof Error ? err : new Error(String(err))))
    } finally {
      setBusy(null)
    }
  }

  const snoozeCustom = (e: FormEvent) => {
    e.preventDefault()
    const days = Number(custom)
    if (!Number.isInteger(days) || days < 1 || days > MAX_SNOOZE_DAYS) {
      setCustomError(`Enter whole days from 1 to ${MAX_SNOOZE_DAYS}.`)
      return
    }
    setCustomError(null)
    void run('custom', () => api.snoozeItem(item.id, days))
  }

  const unmute = (
    <Button size="sm" onClick={() => run('unmute', () => api.unmuteItem(item.id))} busy={busy === 'unmute'}>
      Unmute
    </Button>
  )

  return (
    <Panel title="Snooze or mute">
      {item.muted ? (
        <div className={s.state}>
          <p>
            <strong>Muted.</strong> No alerts for this item until you unmute it.
          </p>
          {unmute}
        </div>
      ) : until ? (
        <div className={s.state}>
          <p>
            <strong>Snoozed until {formatSnoozeUntil(until)}.</strong> Alerts resume after that.
          </p>
          {unmute}
        </div>
      ) : (
        <div className={s.snooze}>
          <p className={s.muted}>Alerts are on. Take a break from this item:</p>
          <div className={s.presets} role="group" aria-label="Snooze for">
            {PRESET_DAYS.map((days) => (
              <Button
                key={days}
                size="sm"
                busy={busy === `${days}`}
                disabled={busy !== null}
                onClick={() => run(`${days}`, () => api.snoozeItem(item.id, days))}
              >
                {days === 1 ? '1 day' : `${days} days`}
              </Button>
            ))}
          </div>
          <form className={s.custom} onSubmit={snoozeCustom} noValidate>
            <NumberField
              label="Custom (days)"
              min={1}
              max={MAX_SNOOZE_DAYS}
              step={1}
              value={custom}
              onChange={(e) => setCustom(e.target.value)}
              error={customError}
            />
            <Button type="submit" size="sm" busy={busy === 'custom'} disabled={busy !== null}>
              Snooze
            </Button>
          </form>
          <Button
            variant="ghost"
            size="sm"
            busy={busy === 'mute'}
            disabled={busy !== null}
            onClick={() => run('mute', () => api.muteItem(item.id))}
          >
            Mute indefinitely
          </Button>
        </div>
      )}
      {error && (
        <p className={s.error} role="alert">
          {error}
        </p>
      )}
    </Panel>
  )
}
