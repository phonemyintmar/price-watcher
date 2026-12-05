import type { WatchedItem } from '../domain/types'

/** A plain active, in-stock item; override what the test cares about. */
export const makeItem = (id: string, over: Partial<WatchedItem> = {}): WatchedItem => ({
  id,
  platform: 'LAZADA',
  url: `https://lazada.co.th/${id}`,
  title: id,
  imageUrl: null,
  shop: null,
  category: 'CLOTHING',
  variant: null,
  currentPrice: 100,
  originalPrice: null,
  targetPrice: null,
  inStock: true,
  listingStatus: 'ACTIVE',
  removalDismissed: false,
  notes: '',
  lastCheckedAt: null,
  lastSuccessAt: null,
  lastError: null,
  snoozedUntil: null,
  muted: false,
  createdAt: '2026-01-01T00:00:00Z',
  ...over,
})
