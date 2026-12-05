import type { ScheduleSettings } from './types'

export const MIN_INTERVAL_HOURS = 4
export const MAX_INTERVAL_HOURS = 6
/** Sale mode checks every hour. */
export const SALE_MODE_INTERVAL_HOURS = 1
/** Jitter must stay well below the shortest (sale mode) interval. */
export const MAX_JITTER_SECONDS = 900

/** Why these settings are invalid, or null if they are fine. */
export function scheduleProblem(s: ScheduleSettings): string | null {
  if (!Number.isFinite(s.intervalHours) || s.intervalHours < MIN_INTERVAL_HOURS || s.intervalHours > MAX_INTERVAL_HOURS) {
    return `Interval must be between ${MIN_INTERVAL_HOURS} and ${MAX_INTERVAL_HOURS} hours.`
  }
  const { jitterSecondsMin: min, jitterSecondsMax: max } = s
  if (!Number.isInteger(min) || !Number.isInteger(max)) return "Jitter 'from' and 'to' must be whole seconds."
  if (min < 0) return "Jitter 'from' can't be negative."
  if (max < min) return "Jitter 'from' must be less than or equal to 'to'."
  if (max > MAX_JITTER_SECONDS) return `Jitter 'to' can be at most ${MAX_JITTER_SECONDS} seconds.`
  if (s.saleModeUntil !== null && Number.isNaN(Date.parse(s.saleModeUntil))) {
    return 'Sale mode end date is not a valid date.'
  }
  return null
}
