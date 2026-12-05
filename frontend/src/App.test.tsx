import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { describe, expect, it, vi } from 'vitest'
import App from './App'
import { ApiProvider } from './api/ApiProvider'
import { HttpPriceWatcherApi } from './api/HttpPriceWatcherApi'
import { MockPriceWatcherApi } from './api/mock/MockPriceWatcherApi'
import type { PriceWatcherApi } from './api/PriceWatcherApi'
import { needsAttention } from './domain/health'

function renderAt(path: string, api: PriceWatcherApi = new MockPriceWatcherApi({ latencyMs: 0, storage: null })) {
  render(
    <MemoryRouter initialEntries={[path]}>
      <ApiProvider api={api}>
        <App />
      </ApiProvider>
    </MemoryRouter>,
  )
  return api
}

describe('App shell', () => {
  it.each([
    ['/', 'Watchlist'],
    ['/items/item-1', 'Item'],
    ['/compare', 'Compare'],
    ['/health', 'Health'],
    ['/settings', 'Settings'],
    ['/nope', 'Page not found'],
  ])('routes %s to the %s page', (path, title) => {
    renderAt(path)
    expect(screen.getByRole('heading', { level: 1, name: title })).toBeInTheDocument()
  })

  it('navigates between pages from the main nav', () => {
    renderAt('/')
    const nav = screen.getByRole('navigation', { name: 'Main' })
    fireEvent.click(within(nav).getByRole('link', { name: /Compare/ }))
    expect(screen.getByRole('heading', { level: 1, name: 'Compare' })).toBeInTheDocument()
    expect(within(nav).getByRole('link', { name: /Compare/ })).toHaveAttribute('aria-current', 'page')
  })

  it('shows how many items need attention on the Health link', async () => {
    const api = renderAt('/')
    const expected = (await api.listHealth()).filter(needsAttention).length
    expect(expected).toBeGreaterThan(0)
    expect(await screen.findByText(`${expected}`)).toBeInTheDocument()
    const link = screen.getByRole('link', { name: /^Health/ })
    expect(link).toHaveAccessibleName(`Health ${expected} items need attention`)
  })

  it('refreshes the Health count right after an in-page check', async () => {
    const api = renderAt('/health')
    const before = (await api.listHealth()).filter(needsAttention).length
    const link = screen.getByRole('link', { name: /^Health/ })
    await waitFor(() => expect(link).toHaveAccessibleName(`Health ${before} items need attention`))

    // Seed item-10 is stale; checking it makes it healthy without leaving the page.
    fireEvent.click(await screen.findByRole('button', { name: 'Check now: Samsung 990 PRO NVMe SSD 2TB' }))
    await waitFor(() => expect(link).toHaveAccessibleName(`Health ${before - 1} items need attention`))
  })

  it('shows the Mock data pill only for an API that can reset', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => Response.json([])))
    renderAt('/settings', new HttpPriceWatcherApi(''))
    expect(screen.getByRole('heading', { level: 1, name: 'Settings' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Mock data' })).not.toBeInTheDocument()
    vi.unstubAllGlobals()
  })

  it('resets mock data after confirmation', async () => {
    const api = new MockPriceWatcherApi({ latencyMs: 0, storage: null })
    renderAt('/', api)
    const reset = vi.spyOn(api, 'reset')
    fireEvent.click(screen.getByRole('button', { name: 'Mock data' }))
    fireEvent.click(screen.getByRole('button', { name: 'Reset data' }))
    await waitFor(() => expect(reset).toHaveBeenCalledOnce())
    await waitFor(() => expect(screen.queryByRole('heading', { name: 'Reset mock data?' })).not.toBeInTheDocument())
  })
})
