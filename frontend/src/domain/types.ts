// Domain types shared by the UI and the API layer. They mirror the JSON the Spring Boot
// backend will send: enum-like values are UPPER_CASE (Java enum names), timestamps are
// ISO-8601 strings, prices are numbers in Thai baht (THB).

export type Platform = 'LAZADA' | 'SHOPEE' | 'SHEIN'

export const PLATFORMS: readonly Platform[] = ['LAZADA', 'SHOPEE', 'SHEIN']

/** Shein items are always CLOTHING; compare groups containing Shein must be all clothing. */
export type ItemCategory = 'CLOTHING' | 'ELECTRONICS' | 'HOME' | 'BEAUTY' | 'OTHER'

export type ListingStatus = 'ACTIVE' | 'REMOVED' | 'PARSER_BROKEN'

export interface WatchedItem {
  id: string
  platform: Platform
  url: string
  title: string
  imageUrl: string | null
  shop: string | null
  category: ItemCategory
  /** Size/colour being watched; required for Shein, usually null elsewhere. */
  variant: string | null
  /** Null until the first successful check. */
  currentPrice: number | null
  /** Advertised "was" / list price, if the listing shows one. */
  originalPrice: number | null
  targetPrice: number | null
  inStock: boolean
  listingStatus: ListingStatus
  /** User chose to keep a REMOVED listing, so stop prompting about it. */
  removalDismissed: boolean
  notes: string
  lastCheckedAt: string | null
  lastSuccessAt: string | null
  lastError: string | null
  /** Alerts are silenced until this time (snooze). */
  snoozedUntil: string | null
  /** Alerts are silenced indefinitely. */
  muted: boolean
  createdAt: string
}

export interface PricePoint {
  timestamp: string
  price: number
  inStock: boolean
}

export interface PriceLow {
  price: number
  timestamp: string
}

export type AlertRule =
  | { kind: 'AT_OR_BELOW_TARGET'; enabled: boolean }
  | { kind: 'PERCENT_DROP'; enabled: boolean; percent: number }
  | { kind: 'ALL_TIME_LOW'; enabled: boolean }
  | { kind: 'BACK_IN_STOCK'; enabled: boolean }
  | { kind: 'PRICE_INCREASE'; enabled: boolean }

export type AlertRuleKind = AlertRule['kind']

export type DealVerdict =
  | 'REAL_DEAL'
  | 'NORMAL'
  | 'PRICIER_THAN_USUAL'
  | 'FAKE_DISCOUNT'
  | 'INSUFFICIENT_DATA'

export interface DealAssessment {
  itemId: string
  verdict: DealVerdict
  currentPrice: number | null
  /** Median of daily closing prices over the last 30 days. */
  median30d: number | null
  low30d: PriceLow | null
  allTimeLow: PriceLow | null
  /** Signed % of current price vs the 30-day median (negative = cheaper). */
  percentVsMedian: number | null
  /** % off claimed against originalPrice, when the listing shows one. */
  advertisedDiscountPercent: number | null
  /** One short human-readable sentence explaining the verdict. */
  explanation: string
}

export interface CompareGroup {
  id: string
  name: string
  itemIds: string[]
}

export interface CheapestResult {
  price: number
  /** More than one id when several items tie on price. */
  itemIds: string[]
}

/** CompareGroup as returned by the API, with the cheapest buyable item(s) resolved. */
export interface CompareGroupView extends CompareGroup {
  cheapest: CheapestResult | null
}

export type HealthStatus = 'OK' | 'STALE' | 'PARSER_BROKEN' | 'DEAD_LISTING'

export interface ItemHealth {
  item: WatchedItem
  status: HealthStatus
  reasons: string[]
}

export type SessionStatus = 'LOGGED_IN' | 'EXPIRED' | 'NOT_LOGGED_IN' | 'LOGIN_IN_PROGRESS'

export interface PlatformSession {
  platform: Platform
  status: SessionStatus
  lastVerifiedAt: string | null
  /** Which account/profile the backend browser is logged in as. */
  accountLabel: string | null
}

export interface ScheduleSettings {
  /** Normal check interval, 4-6 hours. */
  intervalHours: number
  /** Random delay added to each check, to look less bot-like. */
  jitterSecondsMin: number
  jitterSecondsMax: number
  /** Check hourly during big sales. */
  saleMode: boolean
  /** Sale mode switches itself off after this time; null = until turned off. */
  saleModeUntil: string | null
}
