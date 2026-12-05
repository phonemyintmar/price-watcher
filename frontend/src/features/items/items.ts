import type { DealAssessment, HealthStatus, Platform, WatchedItem } from '../../domain/types'

/** Parses a target price field: empty = no target, otherwise a positive amount. */
export function parseTarget(text: string): { value: number | null; error: string | null } {
  if (text.trim() === '') return { value: null, error: null }
  const value = Number(text)
  return Number.isFinite(value) && value > 0
    ? { value, error: null }
    : { value: null, error: 'Enter a price above ฿0, or leave empty for no target.' }
}

export interface WatchlistRow {
  item: WatchedItem
  health: HealthStatus
  deal: DealAssessment | null
}

export type SortKey = 'target' | 'drop' | 'checked'

export const SORT_LABEL: Record<SortKey, string> = {
  target: 'Closest to target',
  drop: 'Biggest drop vs 30-day median',
  checked: 'Recently checked',
}

// Rows without the value sort last, whatever the direction.
const ascending = (a: number | null, b: number | null) => (a === null ? (b === null ? 0 : 1) : b === null ? -1 : a - b)

const targetGap = ({ item }: WatchlistRow) =>
  item.currentPrice !== null && item.targetPrice !== null ? (item.currentPrice - item.targetPrice) / item.targetPrice : null

const SORTERS: Record<SortKey, (a: WatchlistRow, b: WatchlistRow) => number> = {
  target: (a, b) => ascending(targetGap(a), targetGap(b)),
  drop: (a, b) => ascending(a.deal?.percentVsMedian ?? null, b.deal?.percentVsMedian ?? null),
  checked: (a, b) =>
    ascending(
      a.item.lastCheckedAt ? -Date.parse(a.item.lastCheckedAt) : null,
      b.item.lastCheckedAt ? -Date.parse(b.item.lastCheckedAt) : null,
    ),
}

export function filterAndSort(
  rows: WatchlistRow[],
  { platform, search, sort }: { platform: Platform | ''; search: string; sort: SortKey },
): WatchlistRow[] {
  const words = search.toLowerCase().split(/\s+/).filter(Boolean)
  return rows
    .filter(({ item }) => {
      if (platform && item.platform !== platform) return false
      const text = `${item.title} ${item.shop ?? ''} ${item.variant ?? ''}`.toLowerCase()
      return words.every((w) => text.includes(w))
    })
    .sort(SORTERS[sort])
}
