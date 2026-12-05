import { useState, type ReactNode } from 'react'
import { createApi } from './createApi'
import { ApiContext } from './hooks'
import type { PriceWatcherApi } from './PriceWatcherApi'

/** Supplies the API to the tree; pass `api` in tests, otherwise it is built from env once. */
export function ApiProvider({ api, children }: { api?: PriceWatcherApi; children: ReactNode }) {
  const [instance] = useState(() => api ?? createApi())
  return <ApiContext value={instance}>{children}</ApiContext>
}
