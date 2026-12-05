import { describe, expect, it } from 'vitest'
import { alertRulesProblem, DEFAULT_ALERT_RULES } from './alerts'
import { scheduleProblem } from './schedule'
import type { ScheduleSettings } from './types'

describe('alertRulesProblem', () => {
  it('accepts the defaults and several rules of one kind', () => {
    expect(alertRulesProblem(DEFAULT_ALERT_RULES)).toBeNull()
    expect(
      alertRulesProblem([
        { kind: 'PERCENT_DROP', enabled: true, percent: 10 },
        { kind: 'PERCENT_DROP', enabled: false, percent: 25 },
      ]),
    ).toBeNull()
  })

  it.each([
    ['not a list', {}],
    ['unknown kind', [{ kind: 'NOPE', enabled: true }]],
    ['missing enabled', [{ kind: 'ALL_TIME_LOW' }]],
    ['percent too small', [{ kind: 'PERCENT_DROP', enabled: true, percent: 0 }]],
    ['percent missing', [{ kind: 'PERCENT_DROP', enabled: true }]],
    ['null rule', [null]],
  ])('rejects %s', (_, rules) => {
    expect(alertRulesProblem(rules)).not.toBeNull()
  })
})

describe('scheduleProblem', () => {
  const ok: ScheduleSettings = { intervalHours: 4, jitterSecondsMin: 0, jitterSecondsMax: 300, saleMode: true, saleModeUntil: '2026-12-13T00:00:00Z' }

  it('accepts 4-6 hour intervals', () => {
    expect(scheduleProblem(ok)).toBeNull()
    expect(scheduleProblem({ ...ok, intervalHours: 6 })).toBeNull()
  })

  it.each<[Partial<ScheduleSettings>, string]>([
    [{ intervalHours: 3 }, 'Interval must be between 4 and 6 hours.'],
    [{ intervalHours: 7 }, 'Interval must be between 4 and 6 hours.'],
    [{ jitterSecondsMin: 1.5 }, "Jitter 'from' and 'to' must be whole seconds."],
    [{ jitterSecondsMin: 400 }, "Jitter 'from' must be less than or equal to 'to'."],
    [{ jitterSecondsMin: -1 }, "Jitter 'from' can't be negative."],
    [{ jitterSecondsMax: 5000 }, "Jitter 'to' can be at most 900 seconds."],
    [{ saleModeUntil: 'soon' }, 'Sale mode end date is not a valid date.'],
  ])('rejects %o in plain words', (patch, message) => {
    expect(scheduleProblem({ ...ok, ...patch })).toBe(message)
  })
})
