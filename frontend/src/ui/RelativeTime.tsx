import { formatRelative } from './format'

const full = new Intl.DateTimeFormat('en-GB', { dateStyle: 'medium', timeStyle: 'short' })

/**
 * "3h ago" with the exact time on hover. `fallback` shows when there is no timestamp.
 * shortcut: text is computed at render and doesn't tick, fine while pages re-render on navigation/reload.
 */
export function RelativeTime({ value, fallback = 'Never' }: { value: string | null; fallback?: string }) {
  if (!value) return <span>{fallback}</span>
  return (
    <time dateTime={value} title={full.format(new Date(value))}>
      {formatRelative(value)}
    </time>
  )
}
