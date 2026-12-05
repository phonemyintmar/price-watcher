import { formatThb } from '../../domain/pricing'
import type { DealAssessment, DealVerdict } from '../../domain/types'
import { Badge, Panel, cx, type BadgeTone } from '../../ui'
import s from './Deal.module.css'

const VERDICT_LABEL: Record<DealVerdict, string> = {
  REAL_DEAL: 'Real deal',
  NORMAL: 'Normal price',
  PRICIER_THAN_USUAL: 'Pricier than usual',
  FAKE_DISCOUNT: 'Fake discount',
  INSUFFICIENT_DATA: 'Not enough data',
}

const VERDICT_TONE: Record<DealVerdict, BadgeTone> = {
  REAL_DEAL: 'deal',
  NORMAL: 'neutral',
  PRICIER_THAN_USUAL: 'warn',
  FAKE_DISCOUNT: 'error',
  INSUFFICIENT_DATA: 'neutral',
}

/** Compact verdict pill for lists. */
export function DealPill({ verdict }: { verdict: DealVerdict }) {
  return <Badge tone={VERDICT_TONE[verdict]}>{VERDICT_LABEL[verdict]}</Badge>
}

function vsMedian(percent: number): string {
  if (percent === 0) return 'Same as median'
  return `${Math.abs(percent)}% ${percent < 0 ? 'below' : 'above'}`
}

/** "Is this a real deal?": today's price against the 30-day median, with the API's explanation. */
export function DealPanel({ deal }: { deal: DealAssessment }) {
  const { verdict, currentPrice, median30d, percentVsMedian, advertisedDiscountPercent } = deal
  return (
    <Panel title="Is this a real deal?">
      <p className={cx(s.stamp, s[VERDICT_TONE[verdict]])}>{VERDICT_LABEL[verdict]}</p>
      <p className={s.explanation}>{deal.explanation}</p>
      <dl className={s.stats}>
        <div>
          <dt>Today</dt>
          <dd>{currentPrice === null ? '–' : formatThb(currentPrice)}</dd>
        </div>
        <div>
          <dt>30-day median</dt>
          <dd>{median30d === null ? '–' : formatThb(median30d)}</dd>
        </div>
        <div>
          <dt>Difference</dt>
          <dd className={cx(percentVsMedian !== null && (percentVsMedian < 0 ? s.down : percentVsMedian > 0 && s.up))}>
            {percentVsMedian === null ? '–' : vsMedian(percentVsMedian)}
          </dd>
        </div>
        {advertisedDiscountPercent !== null && (
          <div>
            <dt>Shop claims</dt>
            <dd className={cx(verdict === 'FAKE_DISCOUNT' && s.struck)}>{Math.round(advertisedDiscountPercent)}% off</dd>
          </div>
        )}
      </dl>
    </Panel>
  )
}
