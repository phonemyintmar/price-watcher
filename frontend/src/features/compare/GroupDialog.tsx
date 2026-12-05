import { useState } from 'react'
import type { CompareGroupInput } from '../../api/PriceWatcherApi'
import { compareGroupProblem, MIN_COMPARE_GROUP_ITEMS } from '../../domain/compare'
import type { CompareGroup, WatchedItem } from '../../domain/types'
import { Button, Dialog, errorMessage, PlatformBadge, TextField } from '../../ui'
import s from './Compare.module.css'

/** Create or edit a compare group: name plus manually linked watched items. Mount it only while open. */
export function GroupDialog({
  group,
  items,
  onSave,
  onClose,
}: {
  /** null = new group. */
  group: CompareGroup | null
  items: WatchedItem[]
  onSave: (input: CompareGroupInput) => Promise<unknown>
  onClose: () => void
}) {
  const [name, setName] = useState(group?.name ?? '')
  const [selected, setSelected] = useState<string[]>(group?.itemIds ?? [])
  const [attempted, setAttempted] = useState(false)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState<Error | null>(null)

  const picked = items.filter((i) => selected.includes(i.id))
  const problem = compareGroupProblem(picked) ?? (name.trim() ? null : 'Give the group a name.')
  // Don't nag about the item count before the user has picked anything.
  const shownProblem = attempted || picked.length >= MIN_COMPARE_GROUP_ITEMS ? problem : null

  const toggle = (id: string, on: boolean) => setSelected((ids) => (on ? [...ids, id] : ids.filter((x) => x !== id)))

  const save = async () => {
    setAttempted(true)
    if (problem) return
    setSaving(true)
    setError(null)
    try {
      await onSave({ name: name.trim(), itemIds: picked.map((i) => i.id) })
    } catch (err) {
      setSaving(false)
      setError(err instanceof Error ? err : new Error(String(err)))
    }
  }

  return (
    <Dialog
      open
      title={group ? 'Edit compare group' : 'New compare group'}
      onClose={() => !saving && onClose()}
      actions={
        <>
          <Button variant="ghost" onClick={onClose} disabled={saving}>
            Cancel
          </Button>
          <Button variant="primary" onClick={save} busy={saving}>
            {group ? 'Save group' : 'Create group'}
          </Button>
        </>
      }
    >
      <TextField
        label="Name"
        placeholder="e.g. AirPods Pro 2"
        value={name}
        onChange={(e) => setName(e.target.value)}
        maxLength={80}
      />
      <fieldset className={s.picker}>
        <legend>Items to compare</legend>
        <div className={s.choices}>
          {items.map((item) => (
            <label key={item.id} className={s.choice}>
              <input
                type="checkbox"
                checked={selected.includes(item.id)}
                onChange={(e) => toggle(item.id, e.target.checked)}
              />
              <span className={s.choiceText}>
                {item.title}
                <span className={s.choiceMeta}>
                  <PlatformBadge platform={item.platform} />
                  {[item.variant, item.category === 'CLOTHING' ? 'Clothing' : null].filter(Boolean).join(' · ')}
                </span>
              </span>
            </label>
          ))}
        </div>
      </fieldset>
      <p className={s.note}>The same product from different shops. Shein items can only be grouped with clothing.</p>
      {shownProblem && (
        <p className={s.problem} role="alert">
          {shownProblem}
        </p>
      )}
      {error && (
        <p className={s.problem} role="alert">
          {errorMessage(error)}
        </p>
      )}
    </Dialog>
  )
}
