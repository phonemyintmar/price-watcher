import { act, renderHook, waitFor } from '@testing-library/react'
import type { ReactNode } from 'react'
import { describe, expect, it } from 'vitest'
import { ApiProvider } from './ApiProvider'
import { createApi } from './createApi'
import { useApi, useApiQuery } from './hooks'
import { HttpPriceWatcherApi } from './HttpPriceWatcherApi'
import { MockPriceWatcherApi } from './mock/MockPriceWatcherApi'

describe('useApiQuery', () => {
  it('loads data and reloads after a mutation', async () => {
    const api = new MockPriceWatcherApi({ latencyMs: 0, storage: null })
    const wrapper = ({ children }: { children: ReactNode }) => <ApiProvider api={api}>{children}</ApiProvider>
    const { result } = renderHook(() => useApiQuery((a) => a.getItem('item-1'), []), { wrapper })

    expect(result.current.loading).toBe(true)
    await waitFor(() => expect(result.current.data?.id).toBe('item-1'))

    await api.updateItem('item-1', { notes: 'changed' })
    act(() => result.current.reload())
    await waitFor(() => expect(result.current.data?.notes).toBe('changed'))
  })

  it('exposes errors', async () => {
    const api = new MockPriceWatcherApi({ latencyMs: 0, storage: null })
    const wrapper = ({ children }: { children: ReactNode }) => <ApiProvider api={api}>{children}</ApiProvider>
    const { result } = renderHook(() => useApiQuery((a) => a.getItem('missing'), []), { wrapper })
    await waitFor(() => expect(result.current.error?.message).toMatch(/not found/))
    expect(result.current.loading).toBe(false)
  })

  it('requires a provider', () => {
    expect(() => renderHook(() => useApi())).toThrow(/ApiProvider/)
  })
})

describe('createApi', () => {
  it('picks the implementation from env', () => {
    expect(createApi({})).toBeInstanceOf(MockPriceWatcherApi)
    expect(createApi({ VITE_API_MODE: 'http', VITE_API_BASE_URL: 'http://x' })).toBeInstanceOf(HttpPriceWatcherApi)
    expect(() => createApi({ VITE_API_MODE: 'graphql' })).toThrow(/VITE_API_MODE/)
  })
})
