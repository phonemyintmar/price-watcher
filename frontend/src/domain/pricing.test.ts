import { describe, expect, it } from 'vitest'
import { allTimeLow, assessDeal, formatThb, recentLow, recentMedian } from './pricing'
import type { PricePoint } from './types'

const NOW = new Date('2026-12-05T05:00:00Z')
const daysAgo = (d: number) => new Date(NOW.getTime() - d * 86_400_000).toISOString()
const pt = (d: number, price: number, inStock = true): PricePoint => ({ timestamp: daysAgo(d), price, inStock })
/** One point per day for `days` days at `price`. */
const flat = (days: number, price: number) => Array.from({ length: days }, (_, i) => pt(days - i, price))

describe('allTimeLow', () => {
  it('returns null for empty history', () => {
    expect(allTimeLow([])).toBeNull()
  })

  it('ignores out-of-stock points and picks the most recent tie', () => {
    const h = [pt(60, 500), pt(50, 300), pt(40, 100, false), pt(10, 300), pt(1, 450)]
    expect(allTimeLow(h)).toEqual({ price: 300, timestamp: daysAgo(10) })
  })
})

describe('recentLow / recentMedian', () => {
  it('only looks at the last 30 days', () => {
    const h = [pt(45, 100), pt(20, 400), pt(10, 300), pt(5, 500)]
    expect(recentLow(h, NOW)).toEqual({ price: 300, timestamp: daysAgo(10) })
    expect(recentMedian(h, NOW)).toBe(400)
  })

  it('averages the two middle days for an even count', () => {
    expect(recentMedian([pt(3, 100), pt(2, 200), pt(1, 300), pt(0, 400)], NOW)).toBe(250)
  })

  it('uses one closing price per day so hourly sale checks do not dominate', () => {
    const base = Date.parse(daysAgo(2))
    const hourly = Array.from({ length: 10 }, (_, i) => ({
      timestamp: new Date(base + i * 3_600_000).toISOString(),
      price: i === 9 ? 1000 : 500,
      inStock: true,
    }))
    // day -2 closes at 1000 (last point that day), days -4/-3 at 1000 too
    expect(recentMedian([pt(4, 1000), pt(3, 1000), ...hourly], NOW)).toBe(1000)
  })

  it('returns null without data', () => {
    expect(recentMedian([], NOW)).toBeNull()
    expect(recentLow([pt(1, 100, false)], NOW)).toBeNull()
  })
})

describe('assessDeal', () => {
  const item = (currentPrice: number | null, originalPrice: number | null = null) => ({ id: 'x', currentPrice, originalPrice })

  it('needs enough days of history', () => {
    const a = assessDeal(item(100), flat(3, 100), NOW)
    expect(a.verdict).toBe('INSUFFICIENT_DATA')
    expect(a.explanation).toMatch(/3 day/)
  })

  it('needs a current price', () => {
    expect(assessDeal(item(null), flat(30, 100), NOW).verdict).toBe('INSUFFICIENT_DATA')
  })

  it('flags a real deal well below the median', () => {
    const a = assessDeal(item(850), flat(20, 1000), NOW)
    expect(a.verdict).toBe('REAL_DEAL')
    expect(a.median30d).toBe(1000)
    expect(a.percentVsMedian).toBe(-15)
    expect(a.explanation).toBe('฿850 is 15% below the 30-day median of ฿1,000.')
  })

  it('calls a big advertised discount at the usual price fake', () => {
    const a = assessDeal(item(1000, 2000), flat(20, 1000), NOW)
    expect(a.verdict).toBe('FAKE_DISCOUNT')
    expect(a.advertisedDiscountPercent).toBe(50)
    expect(a.explanation).toBe('Claims 50% off ฿2,000, but ฿1,000 is about the same as the usual 30-day median of ฿1,000.')
  })

  it('never says "0% above" for a fake discount at roughly the median', () => {
    expect(assessDeal(item(1003, 2000), flat(20, 1000), NOW).explanation).toContain('฿1,003 is about the same as the usual')
    expect(assessDeal(item(1040, 2000), flat(20, 1000), NOW).explanation).toContain('฿1,040 is 4% above the usual')
  })

  it('still calls a real deal when the discount is big and real', () => {
    expect(assessDeal(item(800, 2000), flat(20, 1000), NOW).verdict).toBe('REAL_DEAL')
  })

  it('is normal near the median and pricier above it', () => {
    expect(assessDeal(item(1050), flat(20, 1000), NOW).verdict).toBe('NORMAL')
    expect(assessDeal(item(950, 1100), flat(20, 1000), NOW).verdict).toBe('NORMAL')
    expect(assessDeal(item(1200), flat(20, 1000), NOW).verdict).toBe('PRICIER_THAN_USUAL')
  })
})

describe('formatThb', () => {
  it('formats baht with separators', () => {
    expect(formatThb(12990)).toBe('฿12,990')
    expect(formatThb(89.5)).toBe('฿89.5')
  })
})
