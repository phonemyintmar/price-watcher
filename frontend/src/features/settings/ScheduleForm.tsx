import { useState, type FormEvent } from 'react'
import { useApi, useApiQuery } from '../../api/hooks'
import { MAX_INTERVAL_HOURS, MAX_JITTER_SECONDS, MIN_INTERVAL_HOURS, scheduleProblem } from '../../domain/schedule'
import type { ScheduleSettings } from '../../domain/types'
import { Button, errorMessage, Loaded, NumberField, Panel, TextField, Toggle } from '../../ui'
import s from './Settings.module.css'

export function ScheduleSettingsPanel() {
  const query = useApiQuery((a) => a.getSchedule(), [])
  return (
    <Panel title="Check schedule">
      <Loaded query={query}>{(settings) => <ScheduleForm initial={settings} />}</Loaded>
    </Panel>
  )
}

const pad = (n: number) => String(n).padStart(2, '0')
/** ISO timestamp -> the local yyyy-mm-dd a date input shows. */
const toDateInput = (iso: string) => {
  const d = new Date(iso)
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`
}
/** Sale mode runs through the whole chosen (local) day, e.g. all of 11.11. */
const endOfDay = (date: string) => new Date(`${date}T23:59:59`).toISOString()
/** Empty inputs are invalid, not 0. */
const num = (value: string) => (value.trim() === '' ? NaN : Number(value))

function ScheduleForm({ initial }: { initial: ScheduleSettings }) {
  const api = useApi()
  const [interval, setIntervalHours] = useState(String(initial.intervalHours))
  const [jitterMin, setJitterMin] = useState(String(initial.jitterSecondsMin))
  const [jitterMax, setJitterMax] = useState(String(initial.jitterSecondsMax))
  const [saleMode, setSaleMode] = useState(initial.saleMode)
  const [saleUntil, setSaleUntil] = useState(initial.saleModeUntil ? toDateInput(initial.saleModeUntil) : '')
  const [attempted, setAttempted] = useState(false)
  const [saving, setSaving] = useState(false)
  // What was last saved, so "Saved" disappears as soon as anything is edited.
  const [saved, setSaved] = useState<string | null>(null)
  const [error, setError] = useState<Error | null>(null)

  const settings: ScheduleSettings = {
    intervalHours: num(interval),
    jitterSecondsMin: num(jitterMin),
    jitterSecondsMax: num(jitterMax),
    saleMode,
    saleModeUntil: saleMode && saleUntil ? endOfDay(saleUntil) : null,
  }
  const problem = scheduleProblem(settings)

  const submit = async (e: FormEvent) => {
    e.preventDefault()
    setAttempted(true)
    if (problem) return
    setSaving(true)
    setError(null)
    try {
      await api.updateSchedule(settings)
      setSaved(JSON.stringify(settings))
    } catch (err) {
      setError(err instanceof Error ? err : new Error(String(err)))
    } finally {
      setSaving(false)
    }
  }

  return (
    <form className={s.form} onSubmit={submit} noValidate>
      <NumberField
        label="Check every (hours)"
        hint={`Between ${MIN_INTERVAL_HOURS} and ${MAX_INTERVAL_HOURS} hours.`}
        min={MIN_INTERVAL_HOURS}
        max={MAX_INTERVAL_HOURS}
        step={0.5}
        value={interval}
        onChange={(e) => setIntervalHours(e.target.value)}
      />
      <fieldset className={s.jitter}>
        <legend>Random delay between items (seconds)</legend>
        <NumberField
          label="From"
          min={0}
          max={MAX_JITTER_SECONDS}
          step={1}
          inputMode="numeric"
          value={jitterMin}
          onChange={(e) => setJitterMin(e.target.value)}
        />
        <NumberField
          label="To"
          min={0}
          max={MAX_JITTER_SECONDS}
          step={1}
          inputMode="numeric"
          value={jitterMax}
          onChange={(e) => setJitterMax(e.target.value)}
        />
        <p className={s.hint}>Spreads checks out so they look less like a bot. Up to {MAX_JITTER_SECONDS} seconds.</p>
      </fieldset>
      <Toggle
        label="Sale mode"
        description="Check every hour during big sales such as 11.11 and 12.12."
        checked={saleMode}
        onChange={setSaleMode}
      />
      {saleMode && (
        <TextField
          label="Sale mode ends"
          hint="Optional. Hourly checks stop after this day; leave empty to keep them until you switch sale mode off."
          type="date"
          value={saleUntil}
          onChange={(e) => setSaleUntil(e.target.value)}
        />
      )}
      {attempted && problem && (
        <p className={s.error} role="alert">
          {problem}
        </p>
      )}
      {error && (
        <p className={s.error} role="alert">
          {errorMessage(error)}
        </p>
      )}
      <div className={s.formActions}>
        <Button type="submit" variant="primary" busy={saving}>
          Save schedule
        </Button>
        {saved === JSON.stringify(settings) && (
          <span className={s.saved} role="status">
            Saved
          </span>
        )}
      </div>
    </form>
  )
}
