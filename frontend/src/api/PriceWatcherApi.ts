import type {
  AlertRule,
  CompareGroupView,
  DealAssessment,
  ItemCategory,
  ItemHealth,
  Platform,
  PlatformSession,
  PricePoint,
  ScheduleSettings,
  WatchedItem,
} from '../domain/types'

/** What the backend found at a URL before the user commits to watching it. */
export interface UrlPreview {
  /** Canonical URL (short links resolved). */
  url: string
  platform: Platform
  title: string
  imageUrl: string | null
  shop: string | null
  category: ItemCategory
  currentPrice: number | null
  originalPrice: number | null
  inStock: boolean
  /** Sizes/variants on offer; the user must pick one when variantRequired (Shein). */
  variantOptions: string[]
  variantRequired: boolean
}

export interface NewItemInput {
  url: string
  variant?: string | null
  targetPrice?: number | null
  notes?: string
}

export interface ItemUpdate {
  targetPrice?: number | null
  notes?: string
}

/** ISO-8601 bounds, both optional (default: full history). */
export interface HistoryRange {
  from?: string
  to?: string
}

export interface CompareGroupInput {
  name: string
  itemIds: string[]
}

/** Thrown by every implementation; status follows HTTP (400 invalid, 404 missing, 409 conflict). */
export class ApiError extends Error {
  readonly status: number
  constructor(status: number, message: string) {
    super(message)
    this.name = 'ApiError'
    this.status = status
  }
}

/**
 * The only thing UI code may depend on. MockPriceWatcherApi and HttpPriceWatcherApi implement it;
 * pick one with VITE_API_MODE (see createApi.ts). REST mapping lives in endpoints.ts.
 */
export abstract class PriceWatcherApi {
  /**
   * Only the in-browser mock has this: throw away local changes and restore the sample data.
   * Its presence is how the UI knows it is showing mock data.
   */
  reset?(): void

  // Items
  abstract listItems(): Promise<WatchedItem[]>
  abstract getItem(id: string): Promise<WatchedItem>
  abstract previewUrl(url: string): Promise<UrlPreview>
  abstract addItem(input: NewItemInput): Promise<WatchedItem>
  abstract updateItem(id: string, update: ItemUpdate): Promise<WatchedItem>
  /** Also removes the item from any compare group. */
  abstract deleteItem(id: string): Promise<void>

  // Price history and deal verdict
  abstract getPriceHistory(itemId: string, range?: HistoryRange): Promise<PricePoint[]>
  abstract getDealAssessment(itemId: string): Promise<DealAssessment>
  /** One assessment per watched item, so list pages need a single request. */
  abstract listDealAssessments(): Promise<DealAssessment[]>

  // Alert rules (the whole list is replaced on save)
  abstract getAlertRules(itemId: string): Promise<AlertRule[]>
  abstract saveAlertRules(itemId: string, rules: AlertRule[]): Promise<AlertRule[]>

  // Snooze / mute
  abstract snoozeItem(itemId: string, days: number): Promise<WatchedItem>
  abstract muteItem(itemId: string): Promise<WatchedItem>
  /** Clears both snooze and mute. */
  abstract unmuteItem(itemId: string): Promise<WatchedItem>

  // Compare groups (link/unlink = update with a new itemIds list)
  abstract listCompareGroups(): Promise<CompareGroupView[]>
  abstract createCompareGroup(input: CompareGroupInput): Promise<CompareGroupView>
  abstract updateCompareGroup(id: string, input: CompareGroupInput): Promise<CompareGroupView>
  abstract deleteCompareGroup(id: string): Promise<void>

  // Health and manual checks
  abstract listHealth(): Promise<ItemHealth[]>
  abstract getItemHealth(itemId: string): Promise<ItemHealth>
  abstract checkItemNow(itemId: string): Promise<ItemHealth>
  abstract checkAllNow(): Promise<ItemHealth[]>

  /** Keep a REMOVED listing (stop prompting). To drop it instead, use deleteItem. */
  abstract keepRemovedItem(itemId: string): Promise<WatchedItem>

  // Platform login sessions (the backend's browser profile)
  abstract listSessions(): Promise<PlatformSession[]>
  abstract startLogin(platform: Platform): Promise<PlatformSession>
  abstract verifySession(platform: Platform): Promise<PlatformSession>

  // Schedule
  abstract getSchedule(): Promise<ScheduleSettings>
  abstract updateSchedule(settings: ScheduleSettings): Promise<ScheduleSettings>
}
