import { describe, expect, it } from 'vitest'
import { cheapestInGroup, compareGroupProblem } from './compare'
import { makeItem } from '../test/fixtures'

const item = makeItem

describe('cheapestInGroup', () => {
  it('returns null for an empty group or no buyable items', () => {
    expect(cheapestInGroup([])).toBeNull()
    expect(cheapestInGroup([item('a', { inStock: false }), item('b', { currentPrice: null })])).toBeNull()
  })

  it('skips out-of-stock, removed and broken listings', () => {
    const items = [
      item('oos', { currentPrice: 10, inStock: false }),
      item('gone', { currentPrice: 20, listingStatus: 'REMOVED' }),
      item('broken', { currentPrice: 30, listingStatus: 'PARSER_BROKEN' }),
      item('ok', { currentPrice: 90 }),
      item('dear', { currentPrice: 120 }),
    ]
    expect(cheapestInGroup(items)).toEqual({ price: 90, itemIds: ['ok'] })
  })

  it('returns every tied item', () => {
    expect(cheapestInGroup([item('a', { currentPrice: 50 }), item('b', { currentPrice: 50 }), item('c')])).toEqual({
      price: 50,
      itemIds: ['a', 'b'],
    })
  })
})

describe('compareGroupProblem', () => {
  it('needs two distinct items', () => {
    expect(compareGroupProblem([item('a')])).toMatch(/at least 2/)
    expect(compareGroupProblem([item('a'), item('a')])).toMatch(/at least 2/)
    expect(compareGroupProblem([item('a', { category: 'HOME' }), item('b', { category: 'HOME' })])).toBeNull()
  })

  it('only lets Shein join all-clothing groups', () => {
    const shein = item('s', { platform: 'SHEIN' })
    expect(compareGroupProblem([shein, item('a')])).toBeNull()
    expect(compareGroupProblem([shein, item('a', { category: 'ELECTRONICS' })])).toMatch(/Shein/)
  })
})
