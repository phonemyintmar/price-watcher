import s from './Price.module.css'
import { cx } from './cx'
import { formatThb } from '../domain/pricing'

const amount = new Intl.NumberFormat('en-US', { maximumFractionDigits: 2 })

/**
 * A THB price. With an `original` higher than `price` it adds the struck-through list price and % off.
 * `deal` puts the yellow sticker behind the price (e.g. a REAL_DEAL verdict or at/below target).
 */
export function Price({
  price,
  original = null,
  size = 'md',
  deal = false,
}: {
  price: number | null
  original?: number | null
  size?: 'sm' | 'md' | 'lg'
  deal?: boolean
}) {
  if (price === null) return <span className={s.missing}>No price yet</span>
  const off = original !== null && original > price ? Math.round((1 - price / original) * 100) : null
  return (
    <span className={cx(s.price, s[size], deal && s.deal)}>
      <span className={s.now}>
        <span className={s.currency}>฿</span>
        {amount.format(price)}
      </span>
      {off !== null && original !== null && (
        <>
          <del className={s.was}>
            <span className="visually-hidden">was </span>
            {formatThb(original)}
          </del>
          <span className={s.off}>−{off}%</span>
        </>
      )}
    </span>
  )
}
