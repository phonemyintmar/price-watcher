import type { HealthStatus, ScheduleSettings, WatchedItem } from './types'
import { formatThb } from './pricing'

/** An item is stale when its last success is older than this many normal check intervals. */
export const STALE_AFTER_INTERVALS = 2

const HOUR_MS = 3_600_000

/** Health of one watched item. Worst status wins; reasons lists every problem found. */
export function classifyHealth(
  item: WatchedItem,
  schedule: ScheduleSettings,
  now: Date,
): { status: HealthStatus; reasons: string[] } {
  const reasons: string[] = []
  let status: HealthStatus = 'OK'

  // Uses the normal interval, not sale mode's, so switching sale mode on doesn't flag everything at once.
  const ageMs = now.getTime() - Date.parse(item.lastSuccessAt ?? item.createdAt)
  if (ageMs > STALE_AFTER_INTERVALS * schedule.intervalHours * HOUR_MS) {
    const ageHours = Math.floor(ageMs / HOUR_MS)
    status = 'STALE'
    reasons.push(
      item.lastSuccessAt
        ? `Last successful check was ${ageHours}h ago (expected every ${schedule.intervalHours}h).`
        : `Never checked successfully since it was added ${ageHours}h ago.`,
    )
    if (item.lastError && item.listingStatus === 'ACTIVE') reasons.push(`Last error: ${item.lastError}`)
  }
  if (item.listingStatus === 'PARSER_BROKEN') {
    status = 'PARSER_BROKEN'
    reasons.unshift(`Page could not be read${item.lastError ? `: ${item.lastError}` : '.'}`)
  }
  if (item.listingStatus === 'REMOVED') {
    status = 'DEAD_LISTING'
    const lastPrice = item.currentPrice === null ? '' : ` Last known price ${formatThb(item.currentPrice)}.`
    reasons.unshift(`Listing was removed or is no longer available.${lastPrice}`)
  }
  return { status, reasons }
}

/** Shown in the Health nav count: any problem, except removed listings the user chose to keep. */
export function needsAttention({ item, status }: { item: WatchedItem; status: HealthStatus }): boolean {
  return status !== 'OK' && !(status === 'DEAD_LISTING' && item.removalDismissed)
}
