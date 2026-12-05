import type { HealthStatus, Platform } from '../domain/types'

export const PLATFORM_LABEL: Record<Platform, string> = {
  LAZADA: 'Lazada',
  SHOPEE: 'Shopee',
  SHEIN: 'Shein',
}

export const HEALTH_LABEL: Record<HealthStatus, string> = {
  OK: 'Healthy',
  STALE: 'Stale',
  PARSER_BROKEN: "Can't read page",
  DEAD_LISTING: 'Listing removed',
}
