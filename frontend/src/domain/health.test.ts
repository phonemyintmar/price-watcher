import { describe, expect, it } from 'vitest'
import { makeItem } from '../test/fixtures'
import { classifyHealth, needsAttention } from './health'
import type { ScheduleSettings } from './types'

const NOW = new Date('2026-12-05T12:00:00Z')
const hoursAgo = (h: number) => new Date(NOW.getTime() - h * 3_600_000).toISOString()
const schedule: ScheduleSettings = { intervalHours: 5, jitterSecondsMin: 0, jitterSecondsMax: 60, saleMode: false, saleModeUntil: null }

describe('classifyHealth', () => {
  it('is OK when checked recently', () => {
    expect(classifyHealth(makeItem('a', { lastSuccessAt: hoursAgo(9) }), schedule, NOW)).toEqual({ status: 'OK', reasons: [] })
  })

  it('is STALE after 2x the interval, with the last error', () => {
    const h = classifyHealth(makeItem('a', { lastSuccessAt: hoursAgo(11), lastError: 'Timeout' }), schedule, NOW)
    expect(h.status).toBe('STALE')
    expect(h.reasons).toEqual(['Last successful check was 11h ago (expected every 5h).', 'Last error: Timeout'])
  })

  it('ignores sale mode when judging staleness', () => {
    const sale = { ...schedule, saleMode: true }
    expect(classifyHealth(makeItem('a', { lastSuccessAt: hoursAgo(3) }), sale, NOW).status).toBe('OK')
  })

  it('treats a never-successful item as stale once old enough', () => {
    expect(classifyHealth(makeItem('a', { createdAt: hoursAgo(1) }), schedule, NOW).status).toBe('OK')
    const h = classifyHealth(makeItem('a', { createdAt: hoursAgo(12) }), schedule, NOW)
    expect(h.status).toBe('STALE')
    expect(h.reasons[0]).toMatch(/Never checked/)
  })

  it('reports parser broken first, keeping the stale reason', () => {
    const h = classifyHealth(
      makeItem('a', { listingStatus: 'PARSER_BROKEN', lastError: 'Price element not found', lastSuccessAt: hoursAgo(72) }),
      schedule,
      NOW,
    )
    expect(h.status).toBe('PARSER_BROKEN')
    expect(h.reasons).toEqual(['Page could not be read: Price element not found', 'Last successful check was 72h ago (expected every 5h).'])
  })

  it('reports removed listings as dead', () => {
    const h = classifyHealth(makeItem('a', { listingStatus: 'REMOVED', lastSuccessAt: hoursAgo(1), currentPrice: 1290 }), schedule, NOW)
    expect(h.status).toBe('DEAD_LISTING')
    expect(h.reasons).toEqual(['Listing was removed or is no longer available. Last known price ฿1,290.'])
  })
})

describe('needsAttention', () => {
  it('flags every problem except removed listings the user kept', () => {
    expect(needsAttention({ item: makeItem('a'), status: 'OK' })).toBe(false)
    expect(needsAttention({ item: makeItem('a'), status: 'STALE' })).toBe(true)
    expect(needsAttention({ item: makeItem('a'), status: 'PARSER_BROKEN' })).toBe(true)
    expect(needsAttention({ item: makeItem('a'), status: 'DEAD_LISTING' })).toBe(true)
    expect(needsAttention({ item: makeItem('a', { removalDismissed: true }), status: 'DEAD_LISTING' })).toBe(false)
  })
})
