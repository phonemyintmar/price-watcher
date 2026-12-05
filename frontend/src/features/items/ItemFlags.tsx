import type { HealthStatus, WatchedItem } from '../../domain/types'
import { Badge, HealthBadge } from '../../ui'
import { activeSnooze, formatSnoozeUntil } from '../alerts/snooze'
import s from './Items.module.css'

/** Status pills: health problem, stock, snooze/mute. Renders nothing for a healthy, in-stock, unsilenced item. */
export function ItemFlags({ item, health }: { item: WatchedItem; health: HealthStatus }) {
  const until = activeSnooze(item)
  if (health === 'OK' && item.inStock && !item.muted && !until) return null
  return (
    <span className={s.flags}>
      {health !== 'OK' && <HealthBadge status={health} />}
      {!item.inStock && <Badge tone="warn">Out of stock</Badge>}
      {item.muted ? (
        <Badge tone="info">Muted</Badge>
      ) : (
        until && <Badge tone="info">Snoozed until {formatSnoozeUntil(until)}</Badge>
      )}
    </span>
  )
}

