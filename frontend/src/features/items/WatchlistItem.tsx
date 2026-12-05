import { Link } from 'react-router'
import { Button, ItemImage, PlatformBadge, Price, RelativeTime } from '../../ui'
import { DealPill } from './Deal'
import { ItemFlags } from './ItemFlags'
import s from './Items.module.css'
import { TargetDistance } from './TargetPrice'
import type { WatchlistRow } from './items'

/** One watched item as a shelf ticket: what it is on the left, the price stub on the right. */
export function WatchlistItem({ row: { item, health, deal }, onDelete }: { row: WatchlistRow; onDelete: () => void }) {
  const atTarget = item.currentPrice !== null && item.targetPrice !== null && item.currentPrice <= item.targetPrice
  return (
    <li className={s.ticket}>
      <ItemImage src={item.imageUrl} title={item.title} platform={item.platform} />
      <div className={s.body}>
        <Link to={`/items/${item.id}`} className={s.title}>
          {item.title}
        </Link>
        <span className={s.meta}>
          <PlatformBadge platform={item.platform} />
          {item.shop}
          {item.variant && <span>· {item.platform === 'SHEIN' ? 'Size' : 'Variant'} {item.variant}</span>}
        </span>
        <ItemFlags item={item} health={health} />
      </div>
      <div className={s.stub}>
        <Price price={item.currentPrice} original={item.originalPrice} deal={deal?.verdict === 'REAL_DEAL' || atTarget} />
        <span className={s.small}>
          <TargetDistance item={item} />
        </span>
        <span className={s.stubFoot}>
          {deal && <DealPill verdict={deal.verdict} />}
          <span className={s.faint}>
            Checked <RelativeTime value={item.lastCheckedAt} />
          </span>
          <Button size="sm" variant="ghost" onClick={onDelete} aria-label={`Delete ${item.title}`}>
            Delete
          </Button>
        </span>
      </div>
    </li>
  )
}
