import { afterEach, describe, expect, it, vi } from 'vitest'
import { HttpPriceWatcherApi } from './HttpPriceWatcherApi'
import { ApiError } from './PriceWatcherApi'

function mockFetch(response: Response) {
  const fn = vi.fn(async (..._args: Parameters<typeof fetch>) => response)
  vi.stubGlobal('fetch', fn)
  return fn
}

describe('HttpPriceWatcherApi', () => {
  afterEach(() => vi.unstubAllGlobals())

  it('sends JSON to the documented path', async () => {
    const fetch = mockFetch(Response.json({ id: '1' }))
    await new HttpPriceWatcherApi('http://api.test/').snoozeItem('a/b', 3)
    const [url, init] = fetch.mock.calls[0]
    expect(url).toBe('http://api.test/api/items/a%2Fb/snooze')
    expect(init).toMatchObject({ method: 'POST', body: '{"days":3}' })
  })

  it('gets list-wide deal verdicts and per-item health in one request each', async () => {
    const fetch = vi.fn(async (..._args: Parameters<typeof globalThis.fetch>) => Response.json([]))
    vi.stubGlobal('fetch', fetch)
    const api = new HttpPriceWatcherApi('')
    await api.listDealAssessments()
    await api.getItemHealth('item-1')
    expect(fetch.mock.calls.map(([url, init]) => [url, init?.method])).toEqual([
      ['/api/deals', 'GET'],
      ['/api/items/item-1/health', 'GET'],
    ])
  })

  it('adds history range as query params', async () => {
    const fetch = mockFetch(Response.json([]))
    await new HttpPriceWatcherApi('').getPriceHistory('1', { from: '2026-11-01T00:00:00Z' })
    expect(fetch.mock.calls[0][0]).toBe('/api/items/1/history?from=2026-11-01T00%3A00%3A00Z')
  })

  it('returns undefined for 204', async () => {
    mockFetch(new Response(null, { status: 204 }))
    await expect(new HttpPriceWatcherApi('').deleteItem('1')).resolves.toBeUndefined()
  })

  it('turns Spring errors into ApiError', async () => {
    mockFetch(Response.json({ detail: 'Target price must be positive' }, { status: 400 }))
    await expect(new HttpPriceWatcherApi('').updateItem('1', { targetPrice: -1 })).rejects.toEqual(
      new ApiError(400, 'Target price must be positive'),
    )
  })

  it('reports network failures as status 0', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('Failed to fetch')))
    const err = await new HttpPriceWatcherApi('').listItems().catch((e: unknown) => e)
    expect(err).toMatchObject({ status: 0 })
  })
})
