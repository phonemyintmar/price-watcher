import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router'
import { describe, expect, it, vi } from 'vitest'
import { ApiProvider } from '../../api/ApiProvider'
import { MockPriceWatcherApi } from '../../api/mock/MockPriceWatcherApi'
import { ItemDetailPage } from '../../pages/ItemDetailPage'
import { WatchlistPage } from '../../pages/WatchlistPage'

function renderAt(path: string, api = new MockPriceWatcherApi({ latencyMs: 0, storage: null })) {
  render(
    <MemoryRouter initialEntries={[path]}>
      <ApiProvider api={api}>
        <Routes>
          <Route path="/" element={<WatchlistPage />} />
          <Route path="/items/:id" element={<ItemDetailPage />} />
        </Routes>
      </ApiProvider>
    </MemoryRouter>,
  )
  return api
}

const tickets = () => within(screen.getByRole('list')).getAllByRole('listitem')

describe('WatchlistPage', () => {
  it('lists every item with price, verdict and status flags', async () => {
    const api = new MockPriceWatcherApi({ latencyMs: 0, storage: null })
    const perItem = vi.spyOn(api, 'getDealAssessment')
    renderAt('/', api)
    expect(await screen.findByText('13 items')).toBeInTheDocument()
    // Verdicts come from the one list call, not one request per item.
    expect(perItem).not.toHaveBeenCalled()
    const airpods = screen.getByRole('link', { name: 'Apple AirPods Pro (2nd generation) USB-C' }).closest('li')!
    expect(within(airpods).getByText('Real deal')).toBeInTheDocument()
    expect(within(airpods).getByText(/Target ฿6,500/)).toBeInTheDocument()
    expect(screen.getAllByText('Fake discount').length).toBeGreaterThan(0)
    expect(screen.getByText('Listing removed')).toBeInTheDocument()
    expect(screen.getByText("Can't read page")).toBeInTheDocument()
    expect(screen.getByText('Stale')).toBeInTheDocument()
    expect(screen.getByText('Muted')).toBeInTheDocument()
    expect(screen.getByText(/Snoozed until/)).toBeInTheDocument()
    expect(screen.getAllByText('Out of stock').length).toBeGreaterThan(0)
  })

  it('filters by platform and search, and sorts closest to target first', async () => {
    renderAt('/')
    await screen.findByText('13 items')
    // Lazada AirPods: ฿6,890 vs target ฿6,500 (6%) is the smallest gap in the seed.
    expect(within(tickets()[0]).getByRole('link', { name: 'Apple AirPods Pro (2nd generation) USB-C' })).toBeInTheDocument()

    fireEvent.change(screen.getByLabelText('Platform'), { target: { value: 'SHEIN' } })
    expect(screen.getByText('3 of 13 items')).toBeInTheDocument()
    fireEvent.change(screen.getByLabelText('Search'), { target: { value: 'skirt' } })
    expect(tickets()).toHaveLength(1)
    fireEvent.change(screen.getByLabelText('Search'), { target: { value: 'airpods' } })
    expect(screen.getByText('No items match')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Clear filters' }))
    expect(screen.getByText('13 items')).toBeInTheDocument()
  })

  it('deletes an item after confirmation', async () => {
    const api = renderAt('/')
    await screen.findByText('13 items')
    fireEvent.click(screen.getByRole('button', { name: 'Delete Xiaomi Robot Vacuum S10+' }))
    fireEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Delete' }))
    expect(await screen.findByText('12 items')).toBeInTheDocument()
    expect((await api.listItems()).some((i) => i.id === 'item-3')).toBe(false)
  })

  it('adds an item and shows it in the list', async () => {
    renderAt('/')
    await screen.findByText('13 items')
    fireEvent.click(screen.getByRole('button', { name: 'Add item' }))
    fireEvent.change(screen.getByLabelText('Product link'), { target: { value: 'https://shopee.co.th/Desk-Lamp-i.1.2' } })
    fireEvent.click(screen.getByRole('button', { name: 'Look up' }))
    fireEvent.click(await screen.findByRole('button', { name: 'Add to watchlist' }))
    expect(await screen.findByText('14 items')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Desk Lamp' })).toBeInTheDocument()
  })
})

describe('ItemDetailPage', () => {
  it('shows the item, deal verdict, alerts and snooze controls', async () => {
    renderAt('/items/item-1')
    expect(screen.getByRole('heading', { level: 1, name: 'Item' })).toBeInTheDocument()
    expect(await screen.findByRole('heading', { level: 1, name: 'Apple AirPods Pro (2nd generation) USB-C' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Open on Lazada/ })).toHaveAttribute('target', '_blank')
    expect(await screen.findByRole('heading', { name: 'Is this a real deal?' })).toBeInTheDocument()
    expect(screen.getByText('Real deal')).toBeInTheDocument()
    expect(await screen.findByRole('switch', { name: /At or below target/ })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: '7 days' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: '90 days' })).toHaveAttribute('aria-pressed', 'true')
  })

  it('edits the target price inline', async () => {
    const api = renderAt('/items/item-1')
    fireEvent.click(await screen.findByRole('button', { name: 'Edit target' }))
    fireEvent.change(screen.getByLabelText('Target price'), { target: { value: '6000' } })
    fireEvent.click(screen.getByRole('button', { name: 'Save' }))
    expect(await screen.findByRole('button', { name: 'Edit target' })).toBeInTheDocument()
    expect(screen.getAllByText(/Target ฿6,000/).length).toBeGreaterThan(0)
    expect((await api.getItem('item-1')).targetPrice).toBe(6000)
  })

  it('flags a stale item like the Health page does', async () => {
    renderAt('/items/item-10')
    expect(await screen.findByRole('heading', { level: 1, name: 'Samsung 990 PRO NVMe SSD 2TB' })).toBeInTheDocument()
    expect(screen.getByText('Stale')).toBeInTheDocument()
  })

  it('shows a not-found state for an unknown id', async () => {
    renderAt('/items/nope')
    expect(await screen.findByRole('heading', { level: 1, name: 'Item not found' })).toBeInTheDocument()
  })

  it('deletes the item and returns to the watchlist', async () => {
    renderAt('/items/item-3')
    fireEvent.click(await screen.findByRole('button', { name: 'Delete' }))
    fireEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Delete' }))
    expect(await screen.findByRole('heading', { level: 1, name: 'Watchlist' })).toBeInTheDocument()
    await waitFor(() => expect(screen.getByText('12 items')).toBeInTheDocument())
  })
})
