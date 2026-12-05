import { alertRulesProblem, DEFAULT_ALERT_RULES, MAX_SNOOZE_DAYS } from '../../domain/alerts'
import { cheapestInGroup, compareGroupProblem } from '../../domain/compare'
import { classifyHealth } from '../../domain/health'
import { detectPlatform } from '../../domain/platform'
import { assessDeal } from '../../domain/pricing'
import { scheduleProblem } from '../../domain/schedule'
import type {
  AlertRule,
  CompareGroup,
  ItemHealth,
  Platform,
  PlatformSession,
  ScheduleSettings,
  WatchedItem,
} from '../../domain/types'
import {
  ApiError,
  PriceWatcherApi,
  type CompareGroupInput,
  type HistoryRange,
  type ItemUpdate,
  type NewItemInput,
  type UrlPreview,
} from '../PriceWatcherApi'
import { createSeed, MOCK_DB_VERSION, type MockDb } from './seed'

export const MOCK_STORAGE_KEY = 'price-watcher:mock-db'
/** Chance that "check now" finds a changed price. */
export const PRICE_CHANGE_CHANCE = 0.3
/** A started mock login counts as done after this long. */
export const MOCK_LOGIN_DURATION_MS = 5_000
const SHEIN_SIZES = ['XS', 'S', 'M', 'L', 'XL']
const DAY_MS = 86_400_000

type KeyValueStorage = Pick<Storage, 'getItem' | 'setItem' | 'removeItem'>

export interface MockOptions {
  /** Where the db is persisted; null = memory only. Default: localStorage. */
  storage?: KeyValueStorage | null
  /** Fake network delay per call. */
  latencyMs?: number
  now?: () => Date
  random?: () => number
}

/** In-browser fake backend: seeded data, simulated latency, persisted to localStorage. */
export class MockPriceWatcherApi extends PriceWatcherApi {
  private readonly storage: KeyValueStorage | null
  private readonly latencyMs: number
  private readonly now: () => Date
  private readonly random: () => number
  private db: MockDb

  constructor(options: MockOptions = {}) {
    super()
    this.storage = options.storage !== undefined ? options.storage : typeof localStorage === 'undefined' ? null : localStorage
    this.latencyMs = options.latencyMs ?? 250
    this.now = options.now ?? (() => new Date())
    this.random = options.random ?? Math.random
    this.db = this.load() ?? createSeed(this.now())
  }

  /** Throw away all changes and go back to the seed data. */
  reset(): void {
    this.db = createSeed(this.now())
    this.save()
  }

  private load(): MockDb | null {
    try {
      const raw = this.storage?.getItem(MOCK_STORAGE_KEY)
      const db = raw ? (JSON.parse(raw) as MockDb) : null
      return db?.version === MOCK_DB_VERSION ? db : null
    } catch {
      return null // corrupt storage: start from the seed rather than crash the app
    }
  }

  private save(): void {
    try {
      this.storage?.setItem(MOCK_STORAGE_KEY, JSON.stringify(this.db))
    } catch (err) {
      console.warn('Mock API could not persist to localStorage', err)
    }
  }

  // Every call: wait, run against the db, persist if it wrote, and hand out copies only.
  private async call<T>(fn: () => T, writes = false): Promise<T> {
    if (this.latencyMs > 0) await new Promise((r) => setTimeout(r, this.latencyMs))
    const result = fn()
    if (writes) this.save()
    return structuredClone(result)
  }

  private item(id: string): WatchedItem {
    const item = this.db.items.find((i) => i.id === id)
    if (!item) throw new ApiError(404, `Item ${id} not found.`)
    return item
  }

  private group(id: string): CompareGroup {
    const group = this.db.groups.find((g) => g.id === id)
    if (!group) throw new ApiError(404, `Compare group ${id} not found.`)
    return group
  }

  private session(platform: Platform): PlatformSession {
    const session = this.db.sessions.find((s) => s.platform === platform)
    if (!session) throw new ApiError(404, `Unknown platform ${platform}.`)
    return session
  }

  private nextId(prefix: string): string {
    return `${prefix}-${this.db.nextId++}`
  }

  private health(item: WatchedItem): ItemHealth {
    return { item, ...classifyHealth(item, this.db.schedule, this.now()) }
  }

  private groupView(group: CompareGroup) {
    const items = this.db.items.filter((i) => group.itemIds.includes(i.id))
    return { ...group, cheapest: cheapestInGroup(items) }
  }

  // Stands in for the backend fetching the page: derives plausible data from the URL itself.
  private fakePreview(url: string): UrlPreview {
    const platform = typeof url === 'string' ? detectPlatform(url) : null
    if (!platform) throw new ApiError(400, 'Only Lazada, Shopee and Shein Thailand product links are supported.')
    const parsed = new URL(/^https?:/i.test(url.trim()) ? url.trim() : `https://${url.trim()}`)
    const canonical = `${parsed.origin}${parsed.pathname}`
    const slug = decodeURIComponent(parsed.pathname.split('/').filter(Boolean).pop() ?? '')
      .replace(/\.html$/, '')
      .replace(/-(i\.?[\d.]+|p-\d+)$/, '')
      .replace(/[-_]+/g, ' ')
      .trim()
    const hash = [...canonical].reduce((h, c) => (h * 31 + c.charCodeAt(0)) >>> 0, 7)
    const price = 99 + (hash % 4900)
    const shein = platform === 'SHEIN'
    return {
      url: canonical,
      platform,
      title: slug.length > 3 ? slug.replace(/\b\w/g, (c) => c.toUpperCase()) : `${platform[0]}${platform.slice(1).toLowerCase()} product`,
      imageUrl: null,
      shop: shein ? 'SHEIN' : 'Mock Shop',
      category: shein ? 'CLOTHING' : 'OTHER',
      currentPrice: price,
      originalPrice: hash % 2 ? Math.round(price * 1.4) : null,
      inStock: true,
      variantOptions: shein ? SHEIN_SIZES : [],
      variantRequired: shein,
    }
  }

  // Items

  listItems() {
    return this.call(() => this.db.items)
  }

  getItem(id: string) {
    return this.call(() => this.item(id))
  }

  previewUrl(url: string) {
    return this.call(() => this.fakePreview(url))
  }

  addItem(input: NewItemInput) {
    return this.call(() => {
      const preview = this.fakePreview(input.url)
      const variant = input.variant?.trim() || null
      if (preview.variantRequired && (!variant || !preview.variantOptions.includes(variant))) {
        throw new ApiError(400, `Pick a size: ${preview.variantOptions.join(', ')}.`)
      }
      checkTargetPrice(input.targetPrice)
      if (this.db.items.some((i) => i.url === preview.url && i.variant === variant)) {
        throw new ApiError(409, 'You are already watching this item.')
      }
      const now = this.now().toISOString()
      const item: WatchedItem = {
        id: this.nextId('item'),
        platform: preview.platform,
        url: preview.url,
        title: preview.title,
        imageUrl: preview.imageUrl,
        shop: preview.shop,
        category: preview.category,
        variant,
        currentPrice: preview.currentPrice,
        originalPrice: preview.originalPrice,
        targetPrice: input.targetPrice ?? null,
        inStock: preview.inStock,
        listingStatus: 'ACTIVE',
        removalDismissed: false,
        notes: input.notes ?? '',
        lastCheckedAt: now,
        lastSuccessAt: now,
        lastError: null,
        snoozedUntil: null,
        muted: false,
        createdAt: now,
      }
      this.db.items.push(item)
      this.db.history[item.id] =
        item.currentPrice === null ? [] : [{ timestamp: now, price: item.currentPrice, inStock: item.inStock }]
      this.db.alertRules[item.id] = structuredClone([...DEFAULT_ALERT_RULES])
      return item
    }, true)
  }

  updateItem(id: string, update: ItemUpdate) {
    return this.call(() => {
      const item = this.item(id)
      if (update.targetPrice !== undefined) {
        checkTargetPrice(update.targetPrice)
        item.targetPrice = update.targetPrice
      }
      if (update.notes !== undefined) item.notes = update.notes
      return item
    }, true)
  }

  deleteItem(id: string) {
    return this.call(() => {
      this.item(id)
      this.db.items = this.db.items.filter((i) => i.id !== id)
      delete this.db.history[id]
      delete this.db.alertRules[id]
      for (const g of this.db.groups) g.itemIds = g.itemIds.filter((itemId) => itemId !== id)
    }, true)
  }

  // History and deal

  getPriceHistory(itemId: string, range: HistoryRange = {}) {
    return this.call(() => {
      this.item(itemId)
      const from = range.from ? Date.parse(range.from) : -Infinity
      const to = range.to ? Date.parse(range.to) : Infinity
      return (this.db.history[itemId] ?? []).filter((p) => {
        const t = Date.parse(p.timestamp)
        return t >= from && t <= to
      })
    })
  }

  private deal(item: WatchedItem) {
    return assessDeal(item, this.db.history[item.id] ?? [], this.now())
  }

  getDealAssessment(itemId: string) {
    return this.call(() => this.deal(this.item(itemId)))
  }

  listDealAssessments() {
    return this.call(() => this.db.items.map((i) => this.deal(i)))
  }

  // Alert rules

  getAlertRules(itemId: string) {
    return this.call(() => {
      this.item(itemId)
      return this.db.alertRules[itemId] ?? []
    })
  }

  saveAlertRules(itemId: string, rules: AlertRule[]) {
    return this.call(() => {
      this.item(itemId)
      const problem = alertRulesProblem(rules)
      if (problem) throw new ApiError(400, problem)
      this.db.alertRules[itemId] = structuredClone(rules)
      return rules
    }, true)
  }

  // Snooze / mute

  snoozeItem(itemId: string, days: number) {
    return this.call(() => {
      const item = this.item(itemId)
      if (!Number.isInteger(days) || days < 1 || days > MAX_SNOOZE_DAYS) {
        throw new ApiError(400, `Snooze for 1 to ${MAX_SNOOZE_DAYS} whole days.`)
      }
      item.snoozedUntil = new Date(this.now().getTime() + days * DAY_MS).toISOString()
      return item
    }, true)
  }

  muteItem(itemId: string) {
    return this.call(() => {
      const item = this.item(itemId)
      item.muted = true
      return item
    }, true)
  }

  unmuteItem(itemId: string) {
    return this.call(() => {
      const item = this.item(itemId)
      item.muted = false
      item.snoozedUntil = null
      return item
    }, true)
  }

  // Compare groups

  listCompareGroups() {
    return this.call(() => this.db.groups.map((g) => this.groupView(g)))
  }

  private validGroupInput(input: CompareGroupInput): CompareGroupInput {
    const name = input.name.trim()
    if (!name) throw new ApiError(400, 'Give the compare group a name.')
    const itemIds = [...new Set(input.itemIds)]
    const problem = compareGroupProblem(itemIds.map((id) => this.item(id)))
    if (problem) throw new ApiError(400, problem)
    return { name, itemIds }
  }

  createCompareGroup(input: CompareGroupInput) {
    return this.call(() => {
      const group = { id: this.nextId('group'), ...this.validGroupInput(input) }
      this.db.groups.push(group)
      return this.groupView(group)
    }, true)
  }

  updateCompareGroup(id: string, input: CompareGroupInput) {
    return this.call(() => {
      const group = this.group(id)
      Object.assign(group, this.validGroupInput(input))
      return this.groupView(group)
    }, true)
  }

  deleteCompareGroup(id: string) {
    return this.call(() => {
      this.group(id)
      this.db.groups = this.db.groups.filter((g) => g.id !== id)
    }, true)
  }

  // Health

  listHealth() {
    return this.call(() => this.db.items.map((i) => this.health(i)))
  }

  getItemHealth(itemId: string) {
    return this.call(() => this.health(this.item(itemId)))
  }

  // Simulated fetch: broken/removed listings keep failing, others succeed and sometimes move price.
  private check(item: WatchedItem): ItemHealth {
    const now = this.now().toISOString()
    item.lastCheckedAt = now
    if (item.listingStatus === 'REMOVED') {
      item.lastError = 'Listing not found (404).'
    } else if (item.listingStatus === 'PARSER_BROKEN') {
      item.lastError ??= 'Price element not found on page.'
    } else {
      item.lastSuccessAt = now
      item.lastError = null
      if (item.currentPrice !== null) {
        if (this.random() < PRICE_CHANGE_CHANCE) {
          item.currentPrice = Math.max(1, Math.round(item.currentPrice * (0.92 + this.random() * 0.16)))
        }
        ;(this.db.history[item.id] ??= []).push({ timestamp: now, price: item.currentPrice, inStock: item.inStock })
      }
    }
    return this.health(item)
  }

  checkItemNow(itemId: string) {
    return this.call(() => this.check(this.item(itemId)), true)
  }

  checkAllNow() {
    return this.call(() => this.db.items.map((i) => this.check(i)), true)
  }

  keepRemovedItem(itemId: string) {
    return this.call(() => {
      const item = this.item(itemId)
      if (item.listingStatus !== 'REMOVED') throw new ApiError(409, 'Only removed listings can be kept.')
      item.removalDismissed = true
      return item
    }, true)
  }

  // Sessions

  // shortcut: login "finishes" by itself after a delay, until the backend drives a real browser login.
  private settleLogin(session: PlatformSession): void {
    const started = this.db.loginStartedAt[session.platform]
    if (session.status !== 'LOGIN_IN_PROGRESS' || !started) return
    if (this.now().getTime() - Date.parse(started) < MOCK_LOGIN_DURATION_MS) return
    session.status = 'LOGGED_IN'
    session.lastVerifiedAt = this.now().toISOString()
    session.accountLabel ??= `Mock ${session.platform.toLowerCase()} account`
    delete this.db.loginStartedAt[session.platform]
  }

  listSessions() {
    return this.call(() => {
      this.db.sessions.forEach((s) => this.settleLogin(s))
      return this.db.sessions
    }, true)
  }

  startLogin(platform: Platform) {
    return this.call(() => {
      const session = this.session(platform)
      session.status = 'LOGIN_IN_PROGRESS'
      this.db.loginStartedAt[platform] = this.now().toISOString()
      return session
    }, true)
  }

  verifySession(platform: Platform) {
    return this.call(() => {
      const session = this.session(platform)
      this.settleLogin(session)
      if (session.status === 'LOGGED_IN') session.lastVerifiedAt = this.now().toISOString()
      return session
    }, true)
  }

  // Schedule

  getSchedule() {
    return this.call(() => this.db.schedule)
  }

  updateSchedule(settings: ScheduleSettings) {
    return this.call(() => {
      const problem = scheduleProblem(settings)
      if (problem) throw new ApiError(400, problem)
      this.db.schedule = structuredClone(settings)
      return this.db.schedule
    }, true)
  }
}

function checkTargetPrice(price: number | null | undefined): void {
  if (price != null && (!Number.isFinite(price) || price <= 0)) {
    throw new ApiError(400, 'Target price must be a positive amount in baht.')
  }
}
