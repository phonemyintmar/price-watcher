import type {
  AlertRule,
  CompareGroupView,
  DealAssessment,
  ItemHealth,
  Platform,
  PlatformSession,
  PricePoint,
  ScheduleSettings,
  WatchedItem,
} from '../domain/types'
import { endpoints } from './endpoints'
import {
  ApiError,
  PriceWatcherApi,
  type CompareGroupInput,
  type HistoryRange,
  type ItemUpdate,
  type NewItemInput,
  type UrlPreview,
} from './PriceWatcherApi'

/** Talks to the Spring Boot backend. baseUrl '' = same origin (Vite proxies /api in dev). */
export class HttpPriceWatcherApi extends PriceWatcherApi {
  private readonly baseUrl: string

  constructor(baseUrl: string) {
    super()
    this.baseUrl = baseUrl.replace(/\/+$/, '')
  }

  private async request<T>(method: string, path: string, body?: unknown): Promise<T> {
    let res: Response
    try {
      res = await fetch(this.baseUrl + path, {
        method,
        headers: body === undefined ? { Accept: 'application/json' } : { Accept: 'application/json', 'Content-Type': 'application/json' },
        body: body === undefined ? undefined : JSON.stringify(body),
      })
    } catch (err) {
      throw new ApiError(0, `Cannot reach the server: ${err instanceof Error ? err.message : String(err)}`)
    }
    if (!res.ok) throw new ApiError(res.status, await errorMessage(res))
    if (res.status === 204) return undefined as T
    return (await res.json()) as T
  }

  listItems() {
    return this.request<WatchedItem[]>('GET', endpoints.items)
  }
  getItem(id: string) {
    return this.request<WatchedItem>('GET', endpoints.item(id))
  }
  previewUrl(url: string) {
    return this.request<UrlPreview>('POST', endpoints.itemPreview, { url })
  }
  addItem(input: NewItemInput) {
    return this.request<WatchedItem>('POST', endpoints.items, input)
  }
  updateItem(id: string, update: ItemUpdate) {
    return this.request<WatchedItem>('PATCH', endpoints.item(id), update)
  }
  deleteItem(id: string) {
    return this.request<void>('DELETE', endpoints.item(id))
  }

  getPriceHistory(itemId: string, range: HistoryRange = {}) {
    const query = new URLSearchParams()
    if (range.from) query.set('from', range.from)
    if (range.to) query.set('to', range.to)
    const qs = query.toString() ? `?${query}` : ''
    return this.request<PricePoint[]>('GET', endpoints.itemHistory(itemId) + qs)
  }
  getDealAssessment(itemId: string) {
    return this.request<DealAssessment>('GET', endpoints.itemDeal(itemId))
  }
  listDealAssessments() {
    return this.request<DealAssessment[]>('GET', endpoints.deals)
  }

  getAlertRules(itemId: string) {
    return this.request<AlertRule[]>('GET', endpoints.itemAlertRules(itemId))
  }
  saveAlertRules(itemId: string, rules: AlertRule[]) {
    return this.request<AlertRule[]>('PUT', endpoints.itemAlertRules(itemId), rules)
  }

  snoozeItem(itemId: string, days: number) {
    return this.request<WatchedItem>('POST', endpoints.itemSnooze(itemId), { days })
  }
  muteItem(itemId: string) {
    return this.request<WatchedItem>('POST', endpoints.itemMute(itemId))
  }
  unmuteItem(itemId: string) {
    return this.request<WatchedItem>('POST', endpoints.itemUnmute(itemId))
  }

  listCompareGroups() {
    return this.request<CompareGroupView[]>('GET', endpoints.compareGroups)
  }
  createCompareGroup(input: CompareGroupInput) {
    return this.request<CompareGroupView>('POST', endpoints.compareGroups, input)
  }
  updateCompareGroup(id: string, input: CompareGroupInput) {
    return this.request<CompareGroupView>('PUT', endpoints.compareGroup(id), input)
  }
  deleteCompareGroup(id: string) {
    return this.request<void>('DELETE', endpoints.compareGroup(id))
  }

  listHealth() {
    return this.request<ItemHealth[]>('GET', endpoints.health)
  }
  getItemHealth(itemId: string) {
    return this.request<ItemHealth>('GET', endpoints.itemHealth(itemId))
  }
  checkItemNow(itemId: string) {
    return this.request<ItemHealth>('POST', endpoints.itemCheck(itemId))
  }
  checkAllNow() {
    return this.request<ItemHealth[]>('POST', endpoints.checkAll)
  }
  keepRemovedItem(itemId: string) {
    return this.request<WatchedItem>('POST', endpoints.itemKeep(itemId))
  }

  listSessions() {
    return this.request<PlatformSession[]>('GET', endpoints.sessions)
  }
  startLogin(platform: Platform) {
    return this.request<PlatformSession>('POST', endpoints.sessionLogin(platform))
  }
  verifySession(platform: Platform) {
    return this.request<PlatformSession>('POST', endpoints.sessionVerify(platform))
  }

  getSchedule() {
    return this.request<ScheduleSettings>('GET', endpoints.schedule)
  }
  updateSchedule(settings: ScheduleSettings) {
    return this.request<ScheduleSettings>('PUT', endpoints.schedule, settings)
  }
}

// Spring Boot errors carry `message` (default error JSON) or `detail` (ProblemDetail).
async function errorMessage(res: Response): Promise<string> {
  const text = await res.text().catch(() => '')
  try {
    const json = JSON.parse(text) as { message?: unknown; detail?: unknown }
    const msg = json.detail ?? json.message
    if (typeof msg === 'string' && msg) return msg
  } catch {
    // not JSON; fall through to the raw text
  }
  return text || `${res.status} ${res.statusText}`
}
