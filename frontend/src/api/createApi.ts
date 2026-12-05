import { HttpPriceWatcherApi } from './HttpPriceWatcherApi'
import { MockPriceWatcherApi } from './mock/MockPriceWatcherApi'
import type { PriceWatcherApi } from './PriceWatcherApi'

/** The one place that decides mock vs real backend (VITE_API_MODE, default mock). */
export function createApi(env: Pick<ImportMetaEnv, 'VITE_API_MODE' | 'VITE_API_BASE_URL'> = import.meta.env): PriceWatcherApi {
  const mode = env.VITE_API_MODE || 'mock'
  if (mode === 'mock') return new MockPriceWatcherApi()
  if (mode === 'http') return new HttpPriceWatcherApi(env.VITE_API_BASE_URL ?? '')
  throw new Error(`Unknown VITE_API_MODE "${mode}" (expected "mock" or "http").`)
}
