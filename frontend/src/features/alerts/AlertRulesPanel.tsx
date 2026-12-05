import { useState } from 'react'
import { useApi, useApiQuery } from '../../api/hooks'
import { ALERT_RULE_KINDS, DEFAULT_ALERT_RULES, MAX_DROP_PERCENT, MIN_DROP_PERCENT } from '../../domain/alerts'
import { formatThb } from '../../domain/pricing'
import type { AlertRule, AlertRuleKind } from '../../domain/types'
import { Button, Loaded, NumberField, Panel, Toggle, errorMessage } from '../../ui'
import s from './Alerts.module.css'

const RULE_LABEL: Record<Exclude<AlertRuleKind, 'PERCENT_DROP'>, string> = {
  AT_OR_BELOW_TARGET: 'At or below target',
  ALL_TIME_LOW: 'New all-time low',
  BACK_IN_STOCK: 'Back in stock',
  PRICE_INCREASE: 'Price went up',
}

function ruleDescription(kind: Exclude<AlertRuleKind, 'PERCENT_DROP'>, targetPrice: number | null): string {
  switch (kind) {
    case 'AT_OR_BELOW_TARGET':
      return targetPrice === null
        ? 'Set a target price first, or this never fires.'
        : `When the price is ${formatThb(targetPrice)} or less.`
    case 'ALL_TIME_LOW':
      return 'When the price beats its lowest ever.'
    case 'BACK_IN_STOCK':
      return 'When a sold-out item or size is available again.'
    case 'PRICE_INCREASE':
      return 'When the price rises, so you can buy before it climbs more.'
  }
}

// Every kind gets a row, so a kind the item has no rule for yet can still be switched on.
function withAllKinds(rules: AlertRule[]): AlertRule[] {
  const missing = DEFAULT_ALERT_RULES.filter((d) => !rules.some((r) => r.kind === d.kind))
  return [...rules, ...missing.map((d) => ({ ...d, enabled: false }))]
}

const percentProblem = (p: number) =>
  Number.isFinite(p) && p >= MIN_DROP_PERCENT && p <= MAX_DROP_PERCENT
    ? null
    : `Enter ${MIN_DROP_PERCENT}–${MAX_DROP_PERCENT}%.`

/** Alert rules for one item: all five kinds, several % drops allowed, saved as one list. */
export function AlertRulesPanel({ itemId, targetPrice }: { itemId: string; targetPrice: number | null }) {
  const query = useApiQuery((api) => api.getAlertRules(itemId), [itemId])
  return (
    <Panel title="Alerts">
      <Loaded query={query}>
        {(rules) => <RulesEditor itemId={itemId} initial={withAllKinds(rules)} targetPrice={targetPrice} />}
      </Loaded>
    </Panel>
  )
}

function RulesEditor({ itemId, initial, targetPrice }: { itemId: string; initial: AlertRule[]; targetPrice: number | null }) {
  const api = useApi()
  const [saved, setSaved] = useState(initial)
  const [rules, setRules] = useState(initial)
  const [busy, setBusy] = useState(false)
  const [status, setStatus] = useState<{ error?: string; ok?: string } | null>(null)

  const dirty = JSON.stringify(rules) !== JSON.stringify(saved)
  const invalid = rules.some((r) => r.kind === 'PERCENT_DROP' && percentProblem(r.percent))
  const dropCount = rules.filter((r) => r.kind === 'PERCENT_DROP').length

  const update = (index: number, change: Partial<AlertRule>) => {
    setRules((all) => all.map((r, i) => (i === index ? ({ ...r, ...change } as AlertRule) : r)))
    setStatus(null)
  }

  const save = async () => {
    setBusy(true)
    setStatus(null)
    try {
      const result = withAllKinds(await api.saveAlertRules(itemId, rules))
      setSaved(result)
      setRules(result)
      setStatus({ ok: 'Alert rules saved.' })
    } catch (err) {
      setStatus({ error: errorMessage(err instanceof Error ? err : new Error(String(err))) })
    } finally {
      setBusy(false)
    }
  }

  // Rows grouped by kind in a fixed order; indices point back into `rules`.
  const rows = ALERT_RULE_KINDS.flatMap((kind) =>
    rules.map((rule, index) => ({ rule, index })).filter(({ rule }) => rule.kind === kind),
  )
  const dropIndexes = rows.filter(({ rule }) => rule.kind === 'PERCENT_DROP').map(({ index }) => index)

  return (
    <div className={s.rules}>
      <ul className={s.ruleList}>
        {rows.map(({ rule, index }) => {
          if (rule.kind !== 'PERCENT_DROP') {
            return (
              <li key={index} className={s.rule}>
                <Toggle
                  label={RULE_LABEL[rule.kind]}
                  description={ruleDescription(rule.kind, targetPrice)}
                  checked={rule.enabled}
                  onChange={(enabled) => update(index, { enabled })}
                />
              </li>
            )
          }
          const dropNumber = dropIndexes.indexOf(index) + 1
          const percent = rule.percent
          return (
            <li key={index} className={s.rule}>
              <Toggle
                label={`Drops by ${Number.isFinite(percent) ? percent : '…'}% or more`}
                description="When the price falls at least this much."
                checked={rule.enabled}
                onChange={(enabled) => update(index, { enabled })}
              />
              <div className={s.percentRow}>
                <NumberField
                  label={dropCount > 1 ? `Drop % (rule ${dropNumber})` : 'Drop %'}
                  min={MIN_DROP_PERCENT}
                  max={MAX_DROP_PERCENT}
                  value={Number.isFinite(percent) ? percent : ''}
                  onChange={(e) => update(index, { percent: e.target.valueAsNumber })}
                  error={percentProblem(percent)}
                />
                {dropCount > 1 && (
                  <Button
                    variant="ghost"
                    size="sm"
                    onClick={() => setRules((all) => all.filter((_, i) => i !== index))}
                    aria-label={`Remove drop rule ${dropNumber}`}
                  >
                    Remove
                  </Button>
                )}
              </div>
            </li>
          )
        })}
      </ul>
      <div className={s.footer}>
        <Button
          variant="ghost"
          size="sm"
          onClick={() => setRules((all) => [...all, { kind: 'PERCENT_DROP', enabled: true, percent: 20 }])}
        >
          Add another % drop
        </Button>
        <Button variant="primary" size="sm" onClick={save} busy={busy} disabled={!dirty || invalid}>
          Save alerts
        </Button>
      </div>
      {status?.ok && (
        <p className={s.ok} role="status">
          {status.ok}
        </p>
      )}
      {status?.error && (
        <p className={s.error} role="alert">
          {status.error}
        </p>
      )}
    </div>
  )
}
