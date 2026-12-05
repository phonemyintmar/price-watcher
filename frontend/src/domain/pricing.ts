import type { DealAssessment, PriceLow, PricePoint } from './types'

/** "Recent" stats (low, median, deal verdict) look back this many days. */
export const RECENT_WINDOW_DAYS = 30
/** Distinct days of in-stock prices needed in the window before judging a deal. */
export const MIN_DAYS_FOR_VERDICT = 7
/** At least this % below the 30-day median is a real deal. */
export const REAL_DEAL_BELOW_MEDIAN_PERCENT = 10
/** More than this % above the 30-day median is pricier than usual. */
export const PRICIER_ABOVE_MEDIAN_PERCENT = 10
/** An advertised discount this big (vs originalPrice) is a claim worth checking... */
export const FAKE_DISCOUNT_MIN_ADVERTISED_PERCENT = 30
/** ...and it is fake when the price is less than this % below the 30-day median. */
export const FAKE_DISCOUNT_MAX_BELOW_MEDIAN_PERCENT = 5

const DAY_MS = 86_400_000
// Thailand is UTC+7 with no DST, so daily buckets follow the shopper's calendar day.
const BANGKOK_OFFSET_MS = 7 * 3_600_000

const thb = new Intl.NumberFormat('en-US', { maximumFractionDigits: 2 })

/** "฿1,290" / "฿89.5". */
export function formatThb(price: number): string {
  return `฿${thb.format(price)}`
}

/** Lowest in-stock price ever; on ties, the most recent time it was seen. */
export function allTimeLow(history: PricePoint[]): PriceLow | null {
  let low: PriceLow | null = null
  for (const p of history) {
    if (!p.inStock) continue
    if (!low || p.price < low.price || (p.price === low.price && Date.parse(p.timestamp) > Date.parse(low.timestamp))) {
      low = { price: p.price, timestamp: p.timestamp }
    }
  }
  return low
}

// Out-of-stock prices are not buyable, so they never count towards lows or medians.
function inStockWithin(history: PricePoint[], now: Date, days: number): PricePoint[] {
  const from = now.getTime() - days * DAY_MS
  return history.filter((p) => {
    const t = Date.parse(p.timestamp)
    return p.inStock && t > from && t <= now.getTime()
  })
}

export function recentLow(history: PricePoint[], now: Date, days = RECENT_WINDOW_DAYS): PriceLow | null {
  return allTimeLow(inStockWithin(history, now, days))
}

// Last price of each Bangkok calendar day, so hourly sale-mode checks don't outweigh normal days.
function dailyCloses(points: PricePoint[]): number[] {
  const byDay = new Map<number, { t: number; price: number }>()
  for (const p of points) {
    const t = Date.parse(p.timestamp)
    const day = Math.floor((t + BANGKOK_OFFSET_MS) / DAY_MS)
    const seen = byDay.get(day)
    if (!seen || t >= seen.t) byDay.set(day, { t, price: p.price })
  }
  return [...byDay.values()].map((d) => d.price)
}

function median(values: number[]): number | null {
  if (values.length === 0) return null
  const sorted = [...values].sort((a, b) => a - b)
  const mid = Math.floor(sorted.length / 2)
  return sorted.length % 2 ? sorted[mid] : (sorted[mid - 1] + sorted[mid]) / 2
}

/** Median of daily closing in-stock prices over the window. */
export function recentMedian(history: PricePoint[], now: Date, days = RECENT_WINDOW_DAYS): number | null {
  return median(dailyCloses(inStockWithin(history, now, days)))
}

const round1 = (n: number) => Math.round(n * 10) / 10

/** "Is this a real deal?": today's price vs the 30-day median and the advertised discount. */
export function assessDeal(
  item: { id: string; currentPrice: number | null; originalPrice: number | null },
  history: PricePoint[],
  now: Date,
): DealAssessment {
  const { currentPrice: price, originalPrice } = item
  const days = dailyCloses(inStockWithin(history, now, RECENT_WINDOW_DAYS)).length
  const median30d = recentMedian(history, now)
  const percentVsMedian = price !== null && median30d ? round1(((price - median30d) / median30d) * 100) : null
  const advertisedDiscountPercent =
    price !== null && originalPrice !== null && originalPrice > price
      ? round1(((originalPrice - price) / originalPrice) * 100)
      : null
  const base = {
    itemId: item.id,
    currentPrice: price,
    median30d,
    low30d: recentLow(history, now),
    allTimeLow: allTimeLow(history),
    percentVsMedian,
    advertisedDiscountPercent,
  }

  if (price === null) {
    return { ...base, verdict: 'INSUFFICIENT_DATA', explanation: 'No price has been fetched yet.' }
  }
  if (median30d === null || percentVsMedian === null || days < MIN_DAYS_FOR_VERDICT) {
    return {
      ...base,
      verdict: 'INSUFFICIENT_DATA',
      explanation: `Only ${days} day(s) of price history in the last ${RECENT_WINDOW_DAYS} days; need ${MIN_DAYS_FOR_VERDICT} to judge.`,
    }
  }

  const priceText = formatThb(price)
  const medianText = formatThb(median30d)
  const diff = Math.abs(Math.round(percentVsMedian))
  if (percentVsMedian <= -REAL_DEAL_BELOW_MEDIAN_PERCENT) {
    return { ...base, verdict: 'REAL_DEAL', explanation: `${priceText} is ${diff}% below the 30-day median of ${medianText}.` }
  }
  if (
    advertisedDiscountPercent !== null &&
    advertisedDiscountPercent >= FAKE_DISCOUNT_MIN_ADVERTISED_PERCENT &&
    percentVsMedian > -FAKE_DISCOUNT_MAX_BELOW_MEDIAN_PERCENT
  ) {
    // Within half a percent rounds to "0% above", so call it the same price instead.
    const vs = percentVsMedian > 0 && diff > 0 ? `${diff}% above` : 'about the same as'
    return {
      ...base,
      verdict: 'FAKE_DISCOUNT',
      explanation: `Claims ${Math.round(advertisedDiscountPercent)}% off ${formatThb(originalPrice!)}, but ${priceText} is ${vs} the usual 30-day median of ${medianText}.`,
    }
  }
  if (percentVsMedian > PRICIER_ABOVE_MEDIAN_PERCENT) {
    return {
      ...base,
      verdict: 'PRICIER_THAN_USUAL',
      explanation: `${priceText} is ${diff}% above the 30-day median of ${medianText}.`,
    }
  }
  return { ...base, verdict: 'NORMAL', explanation: `${priceText} is close to the 30-day median of ${medianText}.` }
}
