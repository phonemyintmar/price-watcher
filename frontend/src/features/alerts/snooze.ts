import type { WatchedItem } from '../../domain/types'

const untilFormat = new Intl.DateTimeFormat('en-GB', {
  weekday: 'short',
  day: 'numeric',
  month: 'short',
  hour: '2-digit',
  minute: '2-digit',
})

/** The snooze end if it is still in the future; an expired snooze no longer silences anything. */
export function activeSnooze(item: WatchedItem, now = Date.now()): Date | null {
  return item.snoozedUntil && Date.parse(item.snoozedUntil) > now ? new Date(item.snoozedUntil) : null
}

export function formatSnoozeUntil(until: Date): string {
  return untilFormat.format(until)
}
