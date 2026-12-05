import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
import { ApiProvider } from '../../api/ApiProvider'
import { MockPriceWatcherApi } from '../../api/mock/MockPriceWatcherApi'
import { AlertRulesPanel } from './AlertRulesPanel'

function setup(itemId: string, targetPrice: number | null = 6500) {
  const api = new MockPriceWatcherApi({ latencyMs: 0, storage: null })
  render(
    <ApiProvider api={api}>
      <AlertRulesPanel itemId={itemId} targetPrice={targetPrice} />
    </ApiProvider>,
  )
  return api
}

describe('AlertRulesPanel', () => {
  it('shows all five rule kinds and saves toggles', async () => {
    const api = setup('item-1')
    const save = vi.spyOn(api, 'saveAlertRules')
    const increase = await screen.findByRole('switch', { name: /Price went up/ })
    for (const name of [/At or below target/, /Drops by 10% or more/, /New all-time low/, /Back in stock/]) {
      expect(screen.getByRole('switch', { name })).toBeInTheDocument()
    }
    expect(screen.getByText('When the price is ฿6,500 or less.')).toBeInTheDocument()
    const saveButton = screen.getByRole('button', { name: 'Save alerts' })
    expect(saveButton).toBeDisabled()

    fireEvent.click(increase)
    fireEvent.click(screen.getByRole('switch', { name: /Drops by 10% or more/ }))
    fireEvent.click(saveButton)

    expect(await screen.findByText('Alert rules saved.')).toBeInTheDocument()
    expect(save).toHaveBeenCalledWith('item-1', expect.arrayContaining([
      { kind: 'PRICE_INCREASE', enabled: true },
      { kind: 'PERCENT_DROP', enabled: true, percent: 10 },
      { kind: 'AT_OR_BELOW_TARGET', enabled: true },
    ]))
    expect(await api.getAlertRules('item-1')).toContainEqual({ kind: 'PRICE_INCREASE', enabled: true })
    expect(saveButton).toBeDisabled()
  })

  it('validates the drop percentage and blocks saving', async () => {
    setup('item-1')
    const percent = await screen.findByLabelText('Drop %')
    fireEvent.change(percent, { target: { value: '95' } })
    expect(screen.getByText('Enter 1–90%.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Save alerts' })).toBeDisabled()
    fireEvent.change(percent, { target: { value: '25' } })
    expect(screen.queryByText('Enter 1–90%.')).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Save alerts' })).toBeEnabled()
  })

  it('keeps several % drop rules and fills in missing kinds as off', async () => {
    const api = setup('item-13', null)
    expect(await screen.findByRole('switch', { name: /Drops by 20% or more/ })).toBeChecked()
    expect(screen.getByRole('switch', { name: /Drops by 35% or more/ })).toBeChecked()
    expect(screen.getByRole('switch', { name: /At or below target/ })).not.toBeChecked()
    expect(screen.getByText('Set a target price first, or this never fires.')).toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: 'Remove drop rule 2' }))
    fireEvent.click(screen.getByRole('button', { name: 'Save alerts' }))
    await screen.findByText('Alert rules saved.')
    const drops = (await api.getAlertRules('item-13')).filter((r) => r.kind === 'PERCENT_DROP')
    expect(drops).toEqual([{ kind: 'PERCENT_DROP', enabled: true, percent: 20 }])
  })

  it('shows a save error from the API', async () => {
    const api = setup('item-1')
    vi.spyOn(api, 'saveAlertRules').mockRejectedValue(new Error('Server said no.'))
    fireEvent.click(await screen.findByRole('switch', { name: /Price went up/ }))
    fireEvent.click(screen.getByRole('button', { name: 'Save alerts' }))
    await waitFor(() => expect(screen.getByRole('alert')).toHaveTextContent('Server said no.'))
  })
})
