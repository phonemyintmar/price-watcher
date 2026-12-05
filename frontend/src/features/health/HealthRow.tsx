import { Link } from 'react-router'
import type { ItemHealth } from '../../domain/types'
import { Button, cx, HealthBadge, PlatformBadge, RelativeTime } from '../../ui'
import s from './Health.module.css'

const exact = new Intl.DateTimeFormat('en-GB', { dateStyle: 'medium', timeStyle: 'short' })

/** One item's check record; problem rows carry a red/amber flag stripe and list their reasons. */
export function HealthRow({
  health: { item, status, reasons },
  checking,
  onCheck,
}: {
  health: ItemHealth
  checking: boolean
  onCheck: () => void
}) {
  return (
    <li className={cx(s.row, s[status])}>
      <div className={s.what}>
        <PlatformBadge platform={item.platform} />
        <Link to={`/items/${item.id}`} className={s.title}>
          {item.title}
        </Link>
        {item.variant && <span className={s.faint}>{item.variant}</span>}
      </div>
      <div className={s.status}>
        <HealthBadge status={status} />
      </div>
      <dl className={s.times}>
        <div>
          <dt>Last success</dt>
          <dd>
            <RelativeTime value={item.lastSuccessAt} />
            {item.lastSuccessAt && <span className={s.faint}>{exact.format(new Date(item.lastSuccessAt))}</span>}
          </dd>
        </div>
        <div>
          <dt>Last attempt</dt>
          <dd>
            <RelativeTime value={item.lastCheckedAt} />
          </dd>
        </div>
      </dl>
      <div className={s.check}>
        <Button size="sm" busy={checking} onClick={onCheck} aria-label={`Check now: ${item.title}`}>
          {checking ? 'Checking…' : 'Check now'}
        </Button>
      </div>
      {status !== 'OK' && reasons.length > 0 && (
        <ul className={s.reasons}>
          {reasons.map((r) => (
            <li key={r}>{r}</li>
          ))}
        </ul>
      )}
    </li>
  )
}
