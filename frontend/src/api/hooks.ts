import { createContext, useCallback, useContext, useEffect, useEffectEvent, useState } from 'react'
import type { PriceWatcherApi } from './PriceWatcherApi'

export const ApiContext = createContext<PriceWatcherApi | null>(null)

/** The API instance from <ApiProvider>. Pages call its methods directly for mutations. */
export function useApi(): PriceWatcherApi {
  const api = useContext(ApiContext)
  if (!api) throw new Error('useApi must be used inside <ApiProvider>.')
  return api
}

/**
 * Signal that item health may have changed (check, keep, add or delete an item), so the shell
 * refetches its Health nav count. The shell provides it; elsewhere (e.g. page tests) it is a no-op.
 */
export const HealthChangedContext = createContext<() => void>(() => {})

export function useHealthChanged(): () => void {
  return useContext(HealthChangedContext)
}

export interface QueryState<T> {
  data: T | undefined
  error: Error | undefined
  loading: boolean
  /** Fetch again, e.g. after a mutation. `data` keeps the previous result while loading. */
  reload: () => void
}

/**
 * Load data from the API; re-loads when `deps` (ids, ranges: JSON-serialisable values) change.
 * shortcut: no caching/dedup between components, switch to TanStack Query if pages start sharing data.
 */
export function useApiQuery<T>(load: (api: PriceWatcherApi) => Promise<T>, deps: unknown[]): QueryState<T> {
  const api = useApi()
  const [version, setVersion] = useState(0)
  const key = `${version}:${JSON.stringify(deps)}`
  // `key` records which request a result belongs to, so loading is derived rather than stored.
  const [result, setResult] = useState<{ key: string; data?: T; error?: Error }>({ key: '' })
  const fetchData = useEffectEvent(() => load(api))
  // Stable, so it can be handed down through context without re-rendering consumers.
  const reload = useCallback(() => setVersion((v) => v + 1), [])

  useEffect(() => {
    let current = true // ignore responses that arrive after deps changed or unmount
    fetchData().then(
      (data) => current && setResult({ key, data }),
      (err: unknown) =>
        current && setResult((r) => ({ key, data: r.data, error: err instanceof Error ? err : new Error(String(err)) })),
    )
    return () => {
      current = false
    }
  }, [key])

  return {
    data: result.data,
    error: result.error,
    loading: result.key !== key,
    reload,
  }
}
