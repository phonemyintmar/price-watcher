import { fireEvent, render, screen, within } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { describe, expect, it, vi } from 'vitest'
import { ApiProvider } from '../../api/ApiProvider'
import { MockPriceWatcherApi } from '../../api/mock/MockPriceWatcherApi'
import { SettingsPage } from '../../pages/SettingsPage'

function renderPage() {
  const api = new MockPriceWatcherApi({ latencyMs: 0, storage: null })
  render(
    <MemoryRouter>
      <ApiProvider api={api}>
        <SettingsPage />
      </ApiProvider>
    </MemoryRouter>,
  )
  return api
}

describe('SettingsPage', () => {
  it('starts a platform login and shows it in progress', async () => {
    const api = renderPage()
    const startLogin = vi.spyOn(api, 'startLogin')
    const card = await screen.findByRole('article', { name: 'Shein' })
    expect(within(card).getByText('Not logged in')).toBeInTheDocument()

    fireEvent.click(within(card).getByRole('button', { name: 'Open login browser' }))
    expect(await within(card).findByText('Login in progress')).toBeInTheDocument()
    expect(startLogin).toHaveBeenCalledWith('SHEIN')
    expect(within(card).getByRole('button', { name: 'Open login browser' })).toBeDisabled()
  })

  it('validates the schedule before saving it', async () => {
    const api = renderPage()
    const update = vi.spyOn(api, 'updateSchedule')
    const interval = await screen.findByLabelText('Check every (hours)')
    const save = screen.getByRole('button', { name: 'Save schedule' })

    fireEvent.change(interval, { target: { value: '8' } })
    fireEvent.click(save)
    expect(await screen.findByRole('alert')).toHaveTextContent('Interval must be between 4 and 6 hours.')

    fireEvent.change(interval, { target: { value: '4' } })
    fireEvent.change(screen.getByLabelText('From'), { target: { value: '400' } })
    fireEvent.change(screen.getByLabelText('To'), { target: { value: '100' } })
    expect(screen.getByRole('alert')).toHaveTextContent("Jitter 'from' must be less than or equal to 'to'.")
    fireEvent.click(save)
    expect(update).not.toHaveBeenCalled()

    fireEvent.change(screen.getByLabelText('To'), { target: { value: '600' } })
    fireEvent.click(screen.getByRole('switch', { name: /Sale mode/ }))
    fireEvent.click(save)
    expect(await screen.findByText('Saved')).toBeInTheDocument()
    expect(update).toHaveBeenCalledWith({
      intervalHours: 4,
      jitterSecondsMin: 400,
      jitterSecondsMax: 600,
      saleMode: true,
      saleModeUntil: null,
    })
  })
})
