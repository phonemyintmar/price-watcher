import { DEFAULT_ALERT_RULES } from '../../domain/alerts'
import type {
  AlertRule,
  CompareGroup,
  ItemCategory,
  ListingStatus,
  Platform,
  PlatformSession,
  PricePoint,
  ScheduleSettings,
  WatchedItem,
} from '../../domain/types'

export interface MockDb {
  version: typeof MOCK_DB_VERSION
  nextId: number
  items: WatchedItem[]
  history: Record<string, PricePoint[]>
  alertRules: Record<string, AlertRule[]>
  groups: CompareGroup[]
  sessions: PlatformSession[]
  /** When a mock login was started, to fake it completing a few seconds later. */
  loginStartedAt: Partial<Record<Platform, string>>
  schedule: ScheduleSettings
}

export const MOCK_DB_VERSION = 1
export const SEED_HISTORY_DAYS = 120

const HOUR_MS = 3_600_000
const DAY_MS = 24 * HOUR_MS

interface SeedItem {
  platform: Platform
  title: string
  shop: string
  category: ItemCategory
  url: string
  variant?: string
  /** Typical everyday price the history wobbles around. */
  base: number
  current: number
  original?: number
  target?: number
  /** Fraction knocked off on double-day sales (9.9, 10.10, 11.11, 12.12...). */
  saleDepth: number
  status?: ListingStatus
  /** Hours since the last successful check (default 2). */
  lastSuccessHoursAgo?: number
  lastError?: string
  /** The last N history points are out of stock. */
  outOfStockPoints?: number
  snoozeDays?: number
  muted?: boolean
  notes?: string
  rules?: AlertRule[]
}

const SEED_ITEMS: SeedItem[] = [
  // 1-2: compare group "AirPods Pro 2"; Lazada is a real deal today.
  { platform: 'LAZADA', title: 'Apple AirPods Pro (2nd generation) USB-C', shop: 'Apple Flagship Store', category: 'ELECTRONICS', url: 'https://www.lazada.co.th/products/apple-airpods-pro-2nd-generation-usb-c-i4512345678.html', base: 7990, current: 6890, original: 8990, target: 6500, saleDepth: 0.2 },
  { platform: 'SHOPEE', title: 'Apple AirPods Pro 2 USB-C (ประกันศูนย์)', shop: 'iStudio by SPVi', category: 'ELECTRONICS', url: 'https://shopee.co.th/Apple-AirPods-Pro-2-USB-C-i.123456789.2345678901', base: 7690, current: 7590, original: 8990, target: 6500, saleDepth: 0.15 },
  // 3: fake discount - "was" price inflated, current is the usual price.
  { platform: 'LAZADA', title: 'Xiaomi Robot Vacuum S10+', shop: 'Xiaomi Official Store', category: 'HOME', url: 'https://www.lazada.co.th/products/xiaomi-robot-vacuum-s10-plus-i3987654321.html', base: 8990, current: 8990, original: 15990, target: 7500, saleDepth: 0.12 },
  { platform: 'SHOPEE', title: 'Laneige Water Sleeping Mask 70ml', shop: 'Laneige Official Shop', category: 'BEAUTY', url: 'https://shopee.co.th/Laneige-Water-Sleeping-Mask-70ml-i.222333444.5556667778', base: 890, current: 690, original: 1100, target: 650, saleDepth: 0.3 },
  // 5-7: compare group "Oversized tee" incl. Shein clothing.
  { platform: 'SHEIN', title: 'SHEIN Basics Oversized Drop Shoulder Tee', shop: 'SHEIN', category: 'CLOTHING', variant: 'M / Black', url: 'https://th.shein.com/Drop-Shoulder-Oversized-Tee-p-12345678.html', base: 289, current: 259, original: 350, target: 220, saleDepth: 0.25 },
  { platform: 'SHOPEE', title: 'Oversized Cotton T-Shirt Unisex', shop: 'Basic Tee BKK', category: 'CLOTHING', variant: 'M / Black', url: 'https://shopee.co.th/Oversized-Cotton-T-Shirt-Unisex-i.333444555.6667778889', base: 199, current: 199, target: 159, saleDepth: 0.2 },
  { platform: 'LAZADA', title: 'Oversized Heavyweight Cotton Tee', shop: 'Streetwear TH', category: 'CLOTHING', variant: 'M / Black', url: 'https://www.lazada.co.th/products/oversized-heavyweight-cotton-tee-i2233445566.html', base: 259, current: 259, original: 390, saleDepth: 0.2 },
  // 8: out of stock (size sold out).
  { platform: 'SHEIN', title: 'SHEIN EZwear Pleated Midi Skirt', shop: 'SHEIN', category: 'CLOTHING', variant: 'S', url: 'https://th.shein.com/Pleated-Midi-Skirt-p-23456789.html', base: 420, current: 399, target: 350, saleDepth: 0.2, outOfStockPoints: 4 },
  // 9: parser broken.
  { platform: 'SHOPEE', title: 'Logitech MX Master 3S Wireless Mouse', shop: 'Logitech Official', category: 'ELECTRONICS', url: 'https://shopee.co.th/Logitech-MX-Master-3S-i.444555666.7778889990', base: 3590, current: 3290, original: 3990, target: 2990, saleDepth: 0.15, status: 'PARSER_BROKEN', lastSuccessHoursAgo: 72, lastError: 'Price element not found on page.' },
  // 10: stale (no success for 30h, timeouts).
  { platform: 'LAZADA', title: 'Samsung 990 PRO NVMe SSD 2TB', shop: 'Samsung Official Store', category: 'ELECTRONICS', url: 'https://www.lazada.co.th/products/samsung-990-pro-2tb-i1122334455.html', base: 5990, current: 5490, original: 7990, target: 4990, saleDepth: 0.18, lastSuccessHoursAgo: 30, lastError: 'Timed out loading page after 30s.' },
  // 11: removed listing.
  { platform: 'SHOPEE', title: 'Nintendo Switch OLED Model (Asia)', shop: 'Game Corner TH', category: 'ELECTRONICS', url: 'https://shopee.co.th/Nintendo-Switch-OLED-i.555666777.8889990001', base: 11490, current: 10990, original: 12990, target: 9990, saleDepth: 0.1, status: 'REMOVED', lastSuccessHoursAgo: 120, lastError: 'Listing not found (404).', outOfStockPoints: 1 },
  // 12: snoozed.
  { platform: 'LAZADA', title: 'Philips Airfryer 3000 Series XL HD9270', shop: 'Philips Official', category: 'HOME', url: 'https://www.lazada.co.th/products/philips-airfryer-xl-hd9270-i6677889900.html', base: 3290, current: 3190, original: 4990, target: 2790, saleDepth: 0.2, snoozeDays: 3, notes: 'For mum, wait for 12.12' },
  // 13: muted, custom rules.
  {
    platform: 'SHEIN', title: 'SHEIN Ribbed Knit Button Cardigan', shop: 'SHEIN', category: 'CLOTHING', variant: 'L / Cream', url: 'https://th.shein.com/Ribbed-Knit-Cardigan-p-34567890.html', base: 459, current: 449, original: 520, saleDepth: 0.3, muted: true,
    rules: [
      { kind: 'PERCENT_DROP', enabled: true, percent: 20 },
      { kind: 'PERCENT_DROP', enabled: true, percent: 35 },
      { kind: 'BACK_IN_STOCK', enabled: false },
    ],
  },
]

// Deterministic PRNG so the seed looks the same on every reset.
function mulberry32(seed: number) {
  return () => {
    seed = (seed + 0x6d2b79f5) | 0
    let t = Math.imul(seed ^ (seed >>> 15), 1 | seed)
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296
  }
}

function buildHistory(spec: SeedItem, lastSuccess: Date, random: () => number): PricePoint[] {
  const points: PricePoint[] = []
  for (let daysAgo = SEED_HISTORY_DAYS; daysAgo >= 0; daysAgo--) {
    // Bangkok calendar date of this point, for double-day (11.11) and payday (25th) sales.
    const at = new Date(lastSuccess.getTime() - daysAgo * DAY_MS)
    const bkk = new Date(at.getTime() + 7 * HOUR_MS)
    const doubleDay = bkk.getUTCMonth() + 1 === bkk.getUTCDate()
    const payday = bkk.getUTCDate() === 25
    const discount = doubleDay ? spec.saleDepth : payday ? spec.saleDepth / 2 : 0
    const noise = 1 + (random() - 0.5) * 0.04
    const price = daysAgo === 0 ? spec.current : Math.round(spec.base * noise * (1 - discount))
    const inStock = daysAgo >= (spec.outOfStockPoints ?? 0)
    points.push({ timestamp: at.toISOString(), price, inStock })
  }
  return points
}

/** A fresh mock database with ~120 days of history ending around `now`. */
export function createSeed(now: Date): MockDb {
  const random = mulberry32(1111)
  const db: MockDb = {
    version: MOCK_DB_VERSION,
    nextId: 100,
    items: [],
    history: {},
    alertRules: {},
    groups: [],
    sessions: [
      { platform: 'LAZADA', status: 'LOGGED_IN', lastVerifiedAt: new Date(now.getTime() - 3 * HOUR_MS).toISOString(), accountLabel: 'Family Lazada account' },
      { platform: 'SHOPEE', status: 'EXPIRED', lastVerifiedAt: new Date(now.getTime() - 9 * DAY_MS).toISOString(), accountLabel: 'Family Shopee account' },
      { platform: 'SHEIN', status: 'NOT_LOGGED_IN', lastVerifiedAt: null, accountLabel: null },
    ],
    loginStartedAt: {},
    schedule: { intervalHours: 5, jitterSecondsMin: 30, jitterSecondsMax: 300, saleMode: false, saleModeUntil: null },
  }

  SEED_ITEMS.forEach((spec, i) => {
    const id = `item-${i + 1}`
    const lastSuccess = new Date(now.getTime() - (spec.lastSuccessHoursAgo ?? 2) * HOUR_MS)
    const history = buildHistory(spec, lastSuccess, random)
    const status = spec.status ?? 'ACTIVE'
    db.history[id] = history
    db.alertRules[id] = structuredClone(spec.rules ?? [...DEFAULT_ALERT_RULES])
    db.items.push({
      id,
      platform: spec.platform,
      url: spec.url,
      title: spec.title,
      imageUrl: null,
      shop: spec.shop,
      category: spec.category,
      variant: spec.variant ?? null,
      currentPrice: spec.current,
      originalPrice: spec.original ?? null,
      targetPrice: spec.target ?? null,
      inStock: history[history.length - 1].inStock,
      listingStatus: status,
      removalDismissed: false,
      notes: spec.notes ?? '',
      // Failing items were retried recently even though the last success is old.
      lastCheckedAt: new Date(now.getTime() - (spec.lastError ? 1 : spec.lastSuccessHoursAgo ?? 2) * HOUR_MS).toISOString(),
      lastSuccessAt: lastSuccess.toISOString(),
      lastError: spec.lastError ?? null,
      snoozedUntil: spec.snoozeDays ? new Date(now.getTime() + spec.snoozeDays * DAY_MS).toISOString() : null,
      muted: spec.muted ?? false,
      createdAt: new Date(now.getTime() - (SEED_HISTORY_DAYS + 1) * DAY_MS).toISOString(),
    })
  })

  db.groups.push(
    { id: 'group-1', name: 'AirPods Pro 2', itemIds: ['item-1', 'item-2'] },
    { id: 'group-2', name: 'Black oversized tee (M)', itemIds: ['item-5', 'item-6', 'item-7'] },
  )
  return db
}
