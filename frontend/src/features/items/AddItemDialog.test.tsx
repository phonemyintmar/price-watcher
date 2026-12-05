import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
import { ApiProvider } from '../../api/ApiProvider'
import { MockPriceWatcherApi } from '../../api/mock/MockPriceWatcherApi'
import { AddItemDialog } from './AddItemDialog'

function setup() {
  const api = new MockPriceWatcherApi({ latencyMs: 0, storage: null })
  const onAdded = vi.fn()
  render(
    <ApiProvider api={api}>
      <AddItemDialog onClose={() => {}} onAdded={onAdded} />
    </ApiProvider>,
  )
  return { api, onAdded }
}

const lookUp = (url: string) => {
  fireEvent.change(screen.getByLabelText('Product link'), { target: { value: url } })
  fireEvent.click(screen.getByRole('button', { name: 'Look up' }))
}

describe('AddItemDialog', () => {
  it('rejects an unsupported link without calling the API', async () => {
    const { api } = setup()
    const preview = vi.spyOn(api, 'previewUrl')
    lookUp('https://www.amazon.com/dp/B0123')
    expect(await screen.findByText(/Only Lazada, Shopee and Shein Thailand/)).toBeInTheDocument()
    expect(screen.getByLabelText('Product link')).toHaveAttribute('aria-invalid', 'true')
    expect(preview).not.toHaveBeenCalled()
  })

  it('previews a Lazada link, suggests a target and adds the item', async () => {
    const { api, onAdded } = setup()
    lookUp('https://www.lazada.co.th/products/anker-power-bank-i123.html')
    expect(await screen.findByText('Anker Power Bank')).toBeInTheDocument()
    expect(screen.queryByLabelText('Size')).not.toBeInTheDocument()
    const preview = await api.previewUrl('https://www.lazada.co.th/products/anker-power-bank-i123.html')
    expect(screen.getByLabelText('Target price')).toHaveValue(Math.round(preview.currentPrice! * 0.9))

    fireEvent.click(screen.getByRole('button', { name: 'Add to watchlist' }))
    await waitFor(() => expect(onAdded).toHaveBeenCalledOnce())
    expect(onAdded.mock.calls[0][0]).toMatchObject({ platform: 'LAZADA', title: 'Anker Power Bank', variant: null })
  })

  it('requires a size for Shein before saving', async () => {
    const { api, onAdded } = setup()
    const add = vi.spyOn(api, 'addItem')
    lookUp('https://th.shein.com/Linen-Shirt-p-99887766.html')
    const size = await screen.findByLabelText('Size')

    fireEvent.click(screen.getByRole('button', { name: 'Add to watchlist' }))
    expect(await screen.findByText('Pick the size you want to watch.')).toBeInTheDocument()
    expect(add).not.toHaveBeenCalled()

    fireEvent.change(size, { target: { value: 'L' } })
    fireEvent.click(screen.getByRole('button', { name: 'Add to watchlist' }))
    await waitFor(() => expect(onAdded).toHaveBeenCalledOnce())
    expect(add).toHaveBeenCalledWith(expect.objectContaining({ variant: 'L' }))
  })

  it('validates the target price', async () => {
    const { api } = setup()
    const add = vi.spyOn(api, 'addItem')
    lookUp('https://shopee.co.th/Some-Lamp-i.1.2')
    fireEvent.change(await screen.findByLabelText('Target price'), { target: { value: '-5' } })
    fireEvent.click(screen.getByRole('button', { name: 'Add to watchlist' }))
    expect(await screen.findByText(/Enter a price above ฿0/)).toBeInTheDocument()
    expect(add).not.toHaveBeenCalled()
  })

  it('shows API errors such as a duplicate item', async () => {
    setup()
    lookUp('https://www.lazada.co.th/products/apple-airpods-pro-2nd-generation-usb-c-i4512345678.html')
    fireEvent.click(await screen.findByRole('button', { name: 'Add to watchlist' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('already watching')
  })
})
