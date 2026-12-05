import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
import { ApiError } from '../api/PriceWatcherApi'
import { ConfirmDialog, ItemImage, Price } from '.'
import { errorMessage, formatRelative } from './format'

describe('formatRelative', () => {
  const now = new Date('2026-12-05T12:00:00Z')
  const at = (ms: number) => new Date(now.getTime() + ms).toISOString()
  it.each([
    [at(-20_000), 'just now'],
    [at(-5 * 60_000), '5m ago'],
    [at(-3 * 3_600_000), '3h ago'],
    [at(-50 * 3_600_000), '2d ago'],
    [at(3 * 86_400_000), 'in 3d'],
    ['2026-09-01T00:00:00Z', '1 Sept 2026'],
  ])('%s -> %s', (iso, text) => {
    expect(formatRelative(iso, now)).toBe(text)
  })
})

describe('errorMessage', () => {
  it('explains network failures', () => {
    expect(errorMessage(new ApiError(0, 'Failed to fetch'))).toMatch(/Can't reach the server/)
    expect(errorMessage(new ApiError(404, 'Item x not found.'))).toBe('Item x not found.')
  })
})

describe('Price', () => {
  it('shows the list price struck through with the discount', () => {
    const { container } = render(<Price price={1290} original={1990} />)
    expect(container).toHaveTextContent('฿1,290')
    expect(container.querySelector('del')).toHaveTextContent('was ฿1,990')
    expect(screen.getByText('−35%')).toBeInTheDocument()
  })

  it('hides a list price that is not higher', () => {
    const { container } = render(<Price price={500} original={500} />)
    expect(container.querySelector('del')).toBeNull()
  })

  it('handles a missing price', () => {
    render(<Price price={null} />)
    expect(screen.getByText('No price yet')).toBeInTheDocument()
  })
})

describe('ItemImage', () => {
  it('falls back to initials when there is no image', () => {
    render(<ItemImage src={null} title="apple airpods pro" platform="LAZADA" />)
    expect(screen.getByText('AA')).toBeInTheDocument()
  })
})

describe('ConfirmDialog', () => {
  it('keeps the dialog open and shows the error when the action fails', async () => {
    const onClose = vi.fn()
    const onConfirm = vi.fn().mockRejectedValueOnce(new Error('Item is in use.')).mockResolvedValueOnce(undefined)
    render(
      <ConfirmDialog open title="Delete item?" confirmLabel="Delete" danger onConfirm={onConfirm} onClose={onClose}>
        This can't be undone.
      </ConfirmDialog>,
    )
    fireEvent.click(screen.getByRole('button', { name: 'Delete' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Item is in use.')
    expect(onClose).not.toHaveBeenCalled()

    fireEvent.click(screen.getByRole('button', { name: 'Delete' }))
    await waitFor(() => expect(onClose).toHaveBeenCalledOnce())
  })
})
