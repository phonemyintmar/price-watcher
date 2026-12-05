import type { AlertRule, AlertRuleKind } from './types'

export const ALERT_RULE_KINDS: readonly AlertRuleKind[] = [
  'AT_OR_BELOW_TARGET',
  'PERCENT_DROP',
  'ALL_TIME_LOW',
  'BACK_IN_STOCK',
  'PRICE_INCREASE',
]
export const MIN_DROP_PERCENT = 1
export const MAX_DROP_PERCENT = 90
/** Snooze takes 1 to this many whole days. */
export const MAX_SNOOZE_DAYS = 365

/** Rules a newly added item starts with. */
export const DEFAULT_ALERT_RULES: readonly AlertRule[] = [
  { kind: 'AT_OR_BELOW_TARGET', enabled: true },
  { kind: 'PERCENT_DROP', enabled: false, percent: 10 },
  { kind: 'ALL_TIME_LOW', enabled: true },
  { kind: 'BACK_IN_STOCK', enabled: true },
  { kind: 'PRICE_INCREASE', enabled: false },
]

/** Why a rule list is invalid, or null. Checks untyped input, since it crosses the API boundary. */
export function alertRulesProblem(rules: unknown): string | null {
  if (!Array.isArray(rules)) return 'Alert rules must be a list.'
  for (const rule of rules as Partial<AlertRule & { percent: number }>[]) {
    if (!rule || !ALERT_RULE_KINDS.includes(rule.kind as AlertRuleKind)) return `Unknown alert rule kind: ${String(rule?.kind)}.`
    if (typeof rule.enabled !== 'boolean') return `Alert rule ${rule.kind} needs enabled true/false.`
    const p = rule.percent
    if (rule.kind === 'PERCENT_DROP' && (typeof p !== 'number' || !Number.isFinite(p) || p < MIN_DROP_PERCENT || p > MAX_DROP_PERCENT)) {
      return `Percent drop must be between ${MIN_DROP_PERCENT}% and ${MAX_DROP_PERCENT}%.`
    }
  }
  return null
}
