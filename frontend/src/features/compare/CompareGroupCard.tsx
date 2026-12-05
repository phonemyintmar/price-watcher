import { Link } from 'react-router'
import { formatThb } from '../../domain/pricing'
import type { CompareGroupView, WatchedItem } from '../../domain/types'
import { Badge, Button, cx, HEALTH_LABEL, ItemImage, Panel, PlatformBadge, Price } from '../../ui'
import s from './Compare.module.css'

/** Why an item can't be the cheapest right now (mirrors cheapestInGroup), or null if it can. */
function unavailable(item: WatchedItem): string | null {
  if (item.listingStatus === 'REMOVED') return HEALTH_LABEL.DEAD_LISTING
  if (item.listingStatus === 'PARSER_BROKEN') return HEALTH_LABEL.PARSER_BROKEN
  if (!item.inStock) return 'Out of stock'
  if (item.currentPrice === null) return 'No price yet'
  return null
}

const saving = (price: number, cheapest: number) =>
  `${formatThb(price - cheapest)} (${Math.round(((price - cheapest) / price) * 100)}%)`

/** One compare group: its linked items side by side, the cheapest buyable one highlighted. */
export function CompareGroupCard({
  group,
  items,
  onEdit,
  onDelete,
}: {
  group: CompareGroupView
  items: WatchedItem[]
  onEdit: () => void
  onDelete: () => void
}) {
  const members = items.filter((i) => group.itemIds.includes(i.id))
  const cheapest = group.cheapest
  const pricier = members
    .filter((i) => !unavailable(i) && cheapest && !cheapest.itemIds.includes(i.id))
    .map((i) => i.currentPrice as number)
  const maxPrice = Math.max(...pricier)

  return (
    <Panel
      title={group.name}
      actions={
        <div className={s.groupActions}>
          <Button size="sm" onClick={onEdit}>
            Edit
          </Button>
          <Button size="sm" variant="ghost" onClick={onDelete}>
            Delete
          </Button>
        </div>
      }
    >
      {!cheapest && <p className={s.note}>None of these can be bought right now.</p>}
      <ul className={s.offers}>
        {members.map((item) => {
          const reason = unavailable(item)
          const isCheapest = !!cheapest?.itemIds.includes(item.id)
          return (
            <li key={item.id} className={cx(s.offer, isCheapest && s.cheapest, reason && s.unavailable)}>
              <div className={s.offerHead}>
                <PlatformBadge platform={item.platform} />
                {isCheapest && <Badge tone="deal">Cheapest now</Badge>}
                {reason && <Badge tone={item.listingStatus === 'ACTIVE' ? 'neutral' : 'error'}>{reason}</Badge>}
              </div>
              <div className={s.offerBody}>
                <ItemImage src={item.imageUrl} title={item.title} platform={item.platform} size={48} />
                <div className={s.offerText}>
                  <Link to={`/items/${item.id}`} className={s.title}>
                    {item.title}
                  </Link>
                  <span className={s.meta}>{[item.shop, item.variant].filter(Boolean).join(' · ')}</span>
                </div>
              </div>
              <Price price={item.currentPrice} original={reason ? null : item.originalPrice} deal={isCheapest} />
              {cheapest && isCheapest && pricier.length > 0 && (
                <p className={s.saving}>Up to {saving(maxPrice, cheapest.price)} less than the others</p>
              )}
              {cheapest && !isCheapest && !reason && item.currentPrice !== null && (
                <p className={s.more}>Cheapest saves {saving(item.currentPrice, cheapest.price)}</p>
              )}
              {reason && item.currentPrice !== null && <p className={s.more}>Last known price</p>}
            </li>
          )
        })}
      </ul>
    </Panel>
  )
}
