import type { Platform } from '../domain/types'

const e = encodeURIComponent

/**
 * Every REST path the Spring Boot backend must serve (JSON in/out). Keep docs/ in sync.
 *
 * | Method | Path                                  | Body / query            | Returns              |
 * |--------|---------------------------------------|-------------------------|----------------------|
 * | GET    | /api/items                            |                         | WatchedItem[]        |
 * | POST   | /api/items                            | NewItemInput            | WatchedItem          |
 * | POST   | /api/items/preview                    | { url }                 | UrlPreview           |
 * | POST   | /api/items/check                      |                         | ItemHealth[]         |
 * | GET    | /api/items/{id}                       |                         | WatchedItem          |
 * | PATCH  | /api/items/{id}                       | ItemUpdate              | WatchedItem          |
 * | DELETE | /api/items/{id}                       |                         | 204                  |
 * | GET    | /api/items/{id}/history               | ?from=&to= (ISO)        | PricePoint[]         |
 * | GET    | /api/items/{id}/deal                  |                         | DealAssessment       |
 * | GET    | /api/items/{id}/health                |                         | ItemHealth           |
 * | GET    | /api/items/{id}/alert-rules           |                         | AlertRule[]          |
 * | PUT    | /api/items/{id}/alert-rules           | AlertRule[]             | AlertRule[]          |
 * | POST   | /api/items/{id}/snooze                | { days }                | WatchedItem          |
 * | POST   | /api/items/{id}/mute                  |                         | WatchedItem          |
 * | POST   | /api/items/{id}/unmute                |                         | WatchedItem          |
 * | POST   | /api/items/{id}/check                 |                         | ItemHealth           |
 * | POST   | /api/items/{id}/keep                  |                         | WatchedItem          |
 * | GET    | /api/compare-groups                   |                         | CompareGroupView[]   |
 * | POST   | /api/compare-groups                   | CompareGroupInput       | CompareGroupView     |
 * | PUT    | /api/compare-groups/{id}              | CompareGroupInput       | CompareGroupView     |
 * | DELETE | /api/compare-groups/{id}              |                         | 204                  |
 * | GET    | /api/deals                            |                         | DealAssessment[]     |
 * | GET    | /api/health                           |                         | ItemHealth[]         |
 * | GET    | /api/sessions                         |                         | PlatformSession[]    |
 * | POST   | /api/sessions/{platform}/login        |                         | PlatformSession      |
 * | POST   | /api/sessions/{platform}/verify       |                         | PlatformSession      |
 * | GET    | /api/settings/schedule                |                         | ScheduleSettings     |
 * | PUT    | /api/settings/schedule                | ScheduleSettings        | ScheduleSettings     |
 *
 * Errors: non-2xx with a JSON body containing `message` or `detail` (Spring ProblemDetail).
 */
export const endpoints = {
  items: '/api/items',
  itemPreview: '/api/items/preview',
  checkAll: '/api/items/check',
  item: (id: string) => `/api/items/${e(id)}`,
  itemHistory: (id: string) => `/api/items/${e(id)}/history`,
  itemDeal: (id: string) => `/api/items/${e(id)}/deal`,
  itemHealth: (id: string) => `/api/items/${e(id)}/health`,
  itemAlertRules: (id: string) => `/api/items/${e(id)}/alert-rules`,
  itemSnooze: (id: string) => `/api/items/${e(id)}/snooze`,
  itemMute: (id: string) => `/api/items/${e(id)}/mute`,
  itemUnmute: (id: string) => `/api/items/${e(id)}/unmute`,
  itemCheck: (id: string) => `/api/items/${e(id)}/check`,
  itemKeep: (id: string) => `/api/items/${e(id)}/keep`,
  compareGroups: '/api/compare-groups',
  compareGroup: (id: string) => `/api/compare-groups/${e(id)}`,
  deals: '/api/deals',
  health: '/api/health',
  sessions: '/api/sessions',
  sessionLogin: (p: Platform) => `/api/sessions/${p}/login`,
  sessionVerify: (p: Platform) => `/api/sessions/${p}/verify`,
  schedule: '/api/settings/schedule',
} as const
