import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import type { DealAssessment } from '../../domain/types'
import { DealPanel, DealPill } from './Deal'

const base: DealAssessment = {
  itemId: 'item-1',
  verdict: 'NORMAL',
  currentPrice: 1000,
  median30d: 1000,
  low30d: null,
  allTimeLow: null,
  percentVsMedian: 0,
  advertisedDiscountPercent: null,
  explanation: '฿1,000 is close to the 30-day median of ฿1,000.',
}

describe('DealPanel', () => {
  it('shows a real deal with median, today and the % below', () => {
    render(
      <DealPanel
        deal={{ ...base, verdict: 'REAL_DEAL', currentPrice: 850, percentVsMedian: -15, explanation: '฿850 is 15% below the 30-day median of ฿1,000.' }}
      />,
    )
    expect(screen.getByText('Real deal')).toBeInTheDocument()
    expect(screen.getByText('฿850')).toBeInTheDocument()
    expect(screen.getByText('฿1,000')).toBeInTheDocument()
    expect(screen.getByText('15% below')).toBeInTheDocument()
    expect(screen.getByText(/15% below the 30-day median/)).toBeInTheDocument()
  })

  it('flags a fake discount and strikes the claimed % off', () => {
    render(
      <DealPanel
        deal={{ ...base, verdict: 'FAKE_DISCOUNT', advertisedDiscountPercent: 43.8, percentVsMedian: 1.2, explanation: 'Claims 44% off.' }}
      />,
    )
    expect(screen.getByText('Fake discount')).toBeInTheDocument()
    expect(screen.getByText('44% off')).toBeInTheDocument()
    expect(screen.getByText('1.2% above')).toBeInTheDocument()
  })

  it('handles insufficient data with dashes', () => {
    render(
      <DealPanel
        deal={{ ...base, verdict: 'INSUFFICIENT_DATA', median30d: null, percentVsMedian: null, explanation: 'Only 2 day(s) of price history.' }}
      />,
    )
    expect(screen.getByText('Not enough data')).toBeInTheDocument()
    expect(screen.getAllByText('–')).toHaveLength(2)
    expect(screen.queryByText('Shop claims')).not.toBeInTheDocument()
  })

  it.each([
    ['PRICIER_THAN_USUAL', 'Pricier than usual'],
    ['NORMAL', 'Normal price'],
  ] as const)('labels the %s pill', (verdict, label) => {
    render(<DealPill verdict={verdict} />)
    expect(screen.getByText(label)).toBeInTheDocument()
  })
})
