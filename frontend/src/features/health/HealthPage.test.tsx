import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { describe, expect, it, vi } from 'vitest'
import { ApiProvider } from '../../api/ApiProvider'
import { MockPriceWatcherApi } from '../../api/mock/MockPriceWatcherApi'
import { HealthPage } from '../../pages/HealthPage'

function renderPage() {
  const api = new MockPriceWatcherApi({ latencyMs: 0, storage: null })
  render(
    <MemoryRouter>
      <ApiProvider api={api}>
        <HealthPage />
      </ApiProvider>
    </MemoryRouter>,
  )
  return api
}

const PROMPT = 'This listing seems to be gone — delete it or keep watching?'
const REMOVED = 'Nintendo Switch OLED Model (Asia)'

describe('HealthPage', () => {
  it('"Check now" updates the row with the new result', async () => {
    const api = renderPage()
    const check = vi.spyOn(api, 'checkItemNow')
    // Seed item-10 is stale; a successful check makes it healthy.
    const button = await screen.findByRole('button', { name: 'Check now: Samsung 990 PRO NVMe SSD 2TB' })
    const row = button.closest('li')!
    expect(within(row).getByText('Stale')).toBeInTheDocument()

    fireEvent.click(button)
    expect(within(row).getByRole('button', { name: /Samsung/ })).toHaveTextContent('Checking…')
    expect(await within(row).findByText('Healthy')).toBeInTheDocument()
    expect(check).toHaveBeenCalledWith('item-10')
    expect(within(row).getByRole('button', { name: /Samsung/ })).toHaveTextContent('Check now')
  })

  it('keeps a removed listing and stops prompting', async () => {
    const api = renderPage()
    const keep = vi.spyOn(api, 'keepRemovedItem')
    const prompt = (await screen.findByRole('heading', { name: PROMPT })).closest('section')!
    expect(prompt).toHaveTextContent(REMOVED)

    fireEvent.click(within(prompt).getByRole('button', { name: 'Keep watching' }))
    await waitFor(() => expect(screen.queryByRole('heading', { name: PROMPT })).not.toBeInTheDocument())
    expect(keep).toHaveBeenCalledWith('item-11')
    // Still listed (and still flagged), just no longer nagging.
    expect(screen.getByRole('button', { name: `Check now: ${REMOVED}` })).toBeInTheDocument()
  })

  it('deletes a removed listing after confirmation', async () => {
    const api = renderPage()
    const del = vi.spyOn(api, 'deleteItem')
    const prompt = (await screen.findByRole('heading', { name: PROMPT })).closest('section')!

    fireEvent.click(within(prompt).getByRole('button', { name: 'Delete' }))
    expect(del).not.toHaveBeenCalled()
    fireEvent.click(screen.getByRole('button', { name: 'Delete item' }))

    await waitFor(() => expect(screen.queryByRole('heading', { name: PROMPT })).not.toBeInTheDocument())
    expect(del).toHaveBeenCalledWith('item-11')
    expect(screen.queryByRole('button', { name: `Check now: ${REMOVED}` })).not.toBeInTheDocument()
  })
})
