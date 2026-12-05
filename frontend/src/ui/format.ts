import { ApiError } from '../api/PriceWatcherApi'

const MINUTE = 60_000
const HOUR = 60 * MINUTE
const DAY = 24 * HOUR

const date = new Intl.DateTimeFormat('en-GB', { day: 'numeric', month: 'short', year: 'numeric' })

/** Compact relative time: "just now", "5m ago", "3h ago", "2d ago", "in 3d"; a date beyond 30 days. */
export function formatRelative(iso: string, now: Date = new Date()): string {
  const diff = Date.parse(iso) - now.getTime()
  const abs = Math.abs(diff)
  if (abs < MINUTE) return 'just now'
  if (abs >= 30 * DAY) return date.format(new Date(iso))
  const text =
    abs < HOUR ? `${Math.floor(abs / MINUTE)}m` : abs < DAY ? `${Math.floor(abs / HOUR)}h` : `${Math.floor(abs / DAY)}d`
  return diff < 0 ? `${text} ago` : `in ${text}`
}

/** User-facing text for a failed API call; network failures (status 0) get a fix-it hint. */
export function errorMessage(error: Error): string {
  if (error instanceof ApiError && error.status === 0) {
    return "Can't reach the server. Check that the backend is running, then try again."
  }
  return error.message
}
