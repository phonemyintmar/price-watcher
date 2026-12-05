import { fireEvent, render, screen } from '@testing-library/react'
import { useState } from 'react'
import { describe, expect, it } from 'vitest'
import { ApiProvider } from '../../api/ApiProvider'
import { MockPriceWatcherApi } from '../../api/mock/MockPriceWatcherApi'
import type { WatchedItem } from '../../domain/types'
import { SnoozePanel } from './SnoozePanel'

function Harness({ initial }: { initial: WatchedItem }) {
  const [item, setItem] = useState(initial)
  return <SnoozePanel item={item} onChange={setItem} />
}

async function setup(itemId: string) {
  const api = new MockPriceWatcherApi({ latencyMs: 0, storage: null })
  const item = await api.getItem(itemId)
  render(
    <ApiProvider api={api}>
      <Harness initial={item} />
    </ApiProvider>,
  )
  return api
}

describe('SnoozePanel', () => {
  it('snoozes with a preset, then unmutes', async () => {
    const api = await setup('item-1')
    fireEvent.click(screen.getByRole('button', { name: '3 days' }))
    expect(await screen.findByText(/Snoozed until/)).toBeInTheDocument()
    const snoozed = await api.getItem('item-1')
    expect(Date.parse(snoozed.snoozedUntil!) - Date.now()).toBeGreaterThan(2.9 * 86_400_000)

    fireEvent.click(screen.getByRole('button', { name: 'Unmute' }))
    expect(await screen.findByText(/Alerts are on/)).toBeInTheDocument()
    expect((await api.getItem('item-1')).snoozedUntil).toBeNull()
  })

  it('validates a custom number of days', async () => {
    const api = await setup('item-1')
    const days = screen.getByLabelText('Custom (days)')
    fireEvent.change(days, { target: { value: '0' } })
    fireEvent.click(screen.getByRole('button', { name: 'Snooze' }))
    expect(screen.getByText('Enter whole days from 1 to 365.')).toBeInTheDocument()

    fireEvent.change(days, { target: { value: '14' } })
    fireEvent.click(screen.getByRole('button', { name: 'Snooze' }))
    expect(await screen.findByText(/Snoozed until/)).toBeInTheDocument()
    expect((await api.getItem('item-1')).snoozedUntil).not.toBeNull()
  })

  it('mutes indefinitely and unmutes a muted item', async () => {
    const api = await setup('item-1')
    fireEvent.click(screen.getByRole('button', { name: 'Mute indefinitely' }))
    expect(await screen.findByText('Muted.')).toBeInTheDocument()
    expect((await api.getItem('item-1')).muted).toBe(true)
    fireEvent.click(screen.getByRole('button', { name: 'Unmute' }))
    expect(await screen.findByText(/Alerts are on/)).toBeInTheDocument()
    expect((await api.getItem('item-1')).muted).toBe(false)
  })

  it('shows the seeded snooze', async () => {
    await setup('item-12')
    expect(screen.getByText(/Snoozed until/)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Unmute' })).toBeInTheDocument()
  })
})
