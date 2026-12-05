import type { CheapestResult, WatchedItem } from './types'

export const MIN_COMPARE_GROUP_ITEMS = 2

/** Cheapest buyable item(s): in stock, listing active, price known. Ties return every id. */
export function cheapestInGroup(items: WatchedItem[]): CheapestResult | null {
  let best: CheapestResult | null = null
  for (const item of items) {
    const price = item.currentPrice
    if (price === null || !item.inStock || item.listingStatus !== 'ACTIVE') continue
    if (!best || price < best.price) best = { price, itemIds: [item.id] }
    else if (price === best.price) best.itemIds.push(item.id)
  }
  return best
}

/** Why these items can't form a compare group, or null if they can. */
export function compareGroupProblem(items: WatchedItem[]): string | null {
  if (new Set(items.map((i) => i.id)).size < MIN_COMPARE_GROUP_ITEMS) {
    return `A compare group needs at least ${MIN_COMPARE_GROUP_ITEMS} different items.`
  }
  if (items.some((i) => i.platform === 'SHEIN') && items.some((i) => i.category !== 'CLOTHING')) {
    return 'Shein items can only be compared with other clothing items.'
  }
  return null
}
