import { fireEvent, render, screen, within } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { describe, expect, it, vi } from 'vitest'
import { ApiProvider } from '../../api/ApiProvider'
import { MockPriceWatcherApi } from '../../api/mock/MockPriceWatcherApi'
import { ComparePage } from '../../pages/ComparePage'

function renderPage() {
  const api = new MockPriceWatcherApi({ latencyMs: 0, storage: null })
  render(
    <MemoryRouter>
      <ApiProvider api={api}>
        <ComparePage />
      </ApiProvider>
    </MemoryRouter>,
  )
  return api
}

const groupCard = async (name: string) => (await screen.findByRole('heading', { name })).closest('section')!

describe('ComparePage', () => {
  it('highlights the cheapest item in a group with the saving vs the others', async () => {
    renderPage()
    // Seed group-2: Shopee tee ฿199 vs Shein ฿259 and Lazada ฿259.
    const group = await groupCard('Black oversized tee (M)')
    const cheapest = within(group).getByText('Cheapest now').closest('li')!
    expect(within(cheapest).getByRole('link', { name: 'Oversized Cotton T-Shirt Unisex' })).toHaveAttribute(
      'href',
      '/items/item-6',
    )
    expect(within(cheapest).getByText('Up to ฿60 (23%) less than the others')).toBeInTheDocument()
    expect(within(group).getAllByText('Cheapest saves ฿60 (23%)')).toHaveLength(2)
  })

  it('blocks linking a Shein item with a non-clothing item', async () => {
    const api = renderPage()
    const create = vi.spyOn(api, 'createCompareGroup')
    await groupCard('AirPods Pro 2')
    fireEvent.click(screen.getByRole('button', { name: 'New group' }))
    const dialog = screen.getByRole('dialog', { name: 'New compare group' })
    fireEvent.change(within(dialog).getByLabelText('Name'), { target: { value: 'Mixed' } })
    fireEvent.click(within(dialog).getByRole('checkbox', { name: /^SHEIN Basics Oversized/ }))
    fireEvent.click(within(dialog).getByRole('checkbox', { name: /^Apple AirPods Pro \(2nd/ }))

    expect(within(dialog).getByRole('alert')).toHaveTextContent('Shein items can only be compared with other clothing items.')
    fireEvent.click(within(dialog).getByRole('button', { name: 'Create group' }))
    expect(create).not.toHaveBeenCalled()
  })

  it('creates a group from picked items', async () => {
    const api = renderPage()
    await groupCard('AirPods Pro 2')
    fireEvent.click(screen.getByRole('button', { name: 'New group' }))
    const dialog = screen.getByRole('dialog', { name: 'New compare group' })
    fireEvent.change(within(dialog).getByLabelText('Name'), { target: { value: 'Cardigan vs skirt' } })
    fireEvent.click(within(dialog).getByRole('checkbox', { name: /^SHEIN Ribbed Knit/ }))
    fireEvent.click(within(dialog).getByRole('checkbox', { name: /^SHEIN EZwear Pleated/ }))
    fireEvent.click(within(dialog).getByRole('button', { name: 'Create group' }))

    const group = await groupCard('Cardigan vs skirt')
    // The skirt is out of stock, so it is shown but can't be the cheapest.
    expect(within(group).getByText('Out of stock')).toBeInTheDocument()
    expect(within(group).getByText('Cheapest now').closest('li')).toHaveTextContent('SHEIN Ribbed Knit Button Cardigan')
    expect((await api.listCompareGroups()).map((g) => g.name)).toContain('Cardigan vs skirt')
  })
})
