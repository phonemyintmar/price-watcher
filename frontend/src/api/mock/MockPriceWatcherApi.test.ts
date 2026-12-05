import { beforeEach, describe, expect, it } from 'vitest'
import { ApiError } from '../PriceWatcherApi'
import { MOCK_LOGIN_DURATION_MS, MOCK_STORAGE_KEY, MockPriceWatcherApi } from './MockPriceWatcherApi'

const START = new Date('2026-12-05T05:00:00Z')

function setup(random = () => 0.99) {
  let now = START
  const api = new MockPriceWatcherApi({ latencyMs: 0, now: () => now, random, storage: localStorage })
  return { api, advance: (ms: number) => (now = new Date(now.getTime() + ms)) }
}

async function rejection(p: Promise<unknown>): Promise<ApiError> {
  const err = await p.then(() => null, (e: unknown) => e)
  expect(err).toBeInstanceOf(ApiError)
  return err as ApiError
}

describe('MockPriceWatcherApi', () => {
  let api: MockPriceWatcherApi
  let advance: (ms: number) => Date
  beforeEach(() => {
    ;({ api, advance } = setup())
  })

  describe('seed', () => {
    it('covers all platforms and the edge cases pages need', async () => {
      const items = await api.listItems()
      expect(items.length).toBeGreaterThanOrEqual(10)
      expect(new Set(items.map((i) => i.platform))).toEqual(new Set(['LAZADA', 'SHOPEE', 'SHEIN']))
      expect(items.some((i) => !i.inStock && i.listingStatus === 'ACTIVE')).toBe(true)

      const health = await api.listHealth()
      const statuses = health.map((h) => h.status)
      expect(statuses).toEqual(expect.arrayContaining(['OK', 'STALE', 'PARSER_BROKEN', 'DEAD_LISTING']))
      expect(await api.getItemHealth('item-10')).toEqual(health.find((h) => h.item.id === 'item-10'))
      expect((await rejection(api.getItemHealth('nope'))).status).toBe(404)

      const deals = await api.listDealAssessments()
      expect(deals.map((d) => d.itemId)).toEqual(items.map((i) => i.id))
      expect(deals.map((d) => d.verdict)).toEqual(expect.arrayContaining(['REAL_DEAL', 'FAKE_DISCOUNT', 'NORMAL']))
      expect(deals[0]).toEqual(await api.getDealAssessment(items[0].id))

      const history = await api.getPriceHistory(items[0].id)
      expect(history.length).toBeGreaterThan(90)
    })

    it('has compare groups including a Shein clothing group, with cheapest resolved', async () => {
      const [groups, items] = await Promise.all([api.listCompareGroups(), api.listItems()])
      expect(groups.length).toBeGreaterThanOrEqual(2)
      const sheinGroup = groups.find((g) => g.itemIds.some((id) => items.find((i) => i.id === id)?.platform === 'SHEIN'))
      expect(sheinGroup?.cheapest).toEqual({ price: 199, itemIds: ['item-6'] })
    })
  })

  describe('items', () => {
    it('previews, adds and deletes an item (and unlinks it from groups)', async () => {
      const url = 'https://th.shein.com/Linen-Shirt-p-999.html?src=share'
      const preview = await api.previewUrl(url)
      expect(preview).toMatchObject({ platform: 'SHEIN', variantRequired: true, category: 'CLOTHING', title: 'Linen Shirt' })
      expect(preview.url).toBe('https://th.shein.com/Linen-Shirt-p-999.html')

      const added = await api.addItem({ url, variant: 'M', targetPrice: 300 })
      expect(added).toMatchObject({ platform: 'SHEIN', variant: 'M', targetPrice: 300, listingStatus: 'ACTIVE' })
      expect(await api.getAlertRules(added.id)).toHaveLength(5)
      expect(await api.getPriceHistory(added.id)).toHaveLength(1)

      await api.updateCompareGroup('group-2', { name: 'Tees', itemIds: ['item-5', 'item-6', added.id] })
      await api.deleteItem(added.id)
      expect((await api.listItems()).some((i) => i.id === added.id)).toBe(false)
      expect((await api.listCompareGroups()).find((g) => g.id === 'group-2')?.itemIds).toEqual(['item-5', 'item-6'])
      expect((await rejection(api.getItem(added.id))).status).toBe(404)
    })

    it('validates new items', async () => {
      expect((await rejection(api.addItem({ url: 'https://amazon.com/x' }))).status).toBe(400)
      expect((await rejection(api.addItem({ url: 'https://th.shein.com/Tee-p-1.html' }))).message).toMatch(/size/)
      expect((await rejection(api.addItem({ url: 'https://shopee.co.th/a-i.1.2', targetPrice: -5 }))).status).toBe(400)
      await api.addItem({ url: 'https://shopee.co.th/a-i.1.2' })
      expect((await rejection(api.addItem({ url: 'https://shopee.co.th/a-i.1.2' }))).status).toBe(409)
    })

    it('updates target and notes', async () => {
      const item = await api.updateItem('item-1', { targetPrice: null, notes: 'birthday' })
      expect(item).toMatchObject({ targetPrice: null, notes: 'birthday' })
    })

    it('returns copies so callers cannot mutate the db', async () => {
      const item = await api.getItem('item-1')
      item.title = 'hacked'
      expect((await api.getItem('item-1')).title).not.toBe('hacked')
    })
  })

  describe('persistence', () => {
    it('survives a new instance and can be reset to the seed', async () => {
      await api.updateItem('item-1', { notes: 'kept' })
      expect(localStorage.getItem(MOCK_STORAGE_KEY)).toContain('kept')
      const again = setup().api
      expect((await again.getItem('item-1')).notes).toBe('kept')
      again.reset()
      expect((await again.getItem('item-1')).notes).toBe('')
    })

    it('falls back to the seed when storage is corrupt', async () => {
      localStorage.setItem(MOCK_STORAGE_KEY, '{not json')
      expect(await setup().api.listItems()).not.toHaveLength(0)
    })
  })

  it('saves alert rules and rejects invalid ones', async () => {
    const rules = [
      { kind: 'PERCENT_DROP', enabled: true, percent: 15 },
      { kind: 'PERCENT_DROP', enabled: true, percent: 30 },
      { kind: 'PRICE_INCREASE', enabled: false },
    ] as const
    await api.saveAlertRules('item-1', [...rules])
    expect(await api.getAlertRules('item-1')).toEqual(rules)
    expect((await rejection(api.saveAlertRules('item-1', [{ kind: 'PERCENT_DROP', enabled: true, percent: 200 }]))).status).toBe(400)
    expect(await api.getAlertRules('item-1')).toEqual(rules)
  })

  it('snoozes, mutes and unmutes', async () => {
    expect((await api.snoozeItem('item-1', 7)).snoozedUntil).toBe('2026-12-12T05:00:00.000Z')
    expect((await rejection(api.snoozeItem('item-1', 0))).status).toBe(400)
    expect((await api.muteItem('item-1')).muted).toBe(true)
    expect(await api.unmuteItem('item-1')).toMatchObject({ muted: false, snoozedUntil: null })
  })

  describe('check now', () => {
    it('records a successful fetch and fixes a stale item', async () => {
      advance(60_000)
      const before = (await api.getPriceHistory('item-10')).length
      const h = await api.checkItemNow('item-10')
      expect(h.status).toBe('OK')
      expect(h.item.lastCheckedAt).toBe(h.item.lastSuccessAt)
      expect(h.item.lastError).toBeNull()
      expect(await api.getPriceHistory('item-10')).toHaveLength(before + 1)
    })

    it('sometimes changes the price', async () => {
      const lucky = setup(() => 0).api // random 0: always changes, by -8%
      const h = await lucky.checkItemNow('item-1')
      expect(h.item.currentPrice).toBe(Math.round(6890 * 0.92))
    })

    it('keeps broken and removed listings failing', async () => {
      expect((await api.checkItemNow('item-9')).status).toBe('PARSER_BROKEN')
      expect((await api.checkItemNow('item-11')).status).toBe('DEAD_LISTING')
      const all = await api.checkAllNow()
      expect(all).toHaveLength((await api.listItems()).length)
    })
  })

  it('keeps removed listings only', async () => {
    expect((await api.keepRemovedItem('item-11')).removalDismissed).toBe(true)
    expect((await rejection(api.keepRemovedItem('item-1'))).status).toBe(409)
  })

  describe('compare groups', () => {
    it('creates with cheapest, validates, and deletes', async () => {
      const g = await api.createCompareGroup({ name: '  SSDs  ', itemIds: ['item-10', 'item-1', 'item-1'] })
      expect(g).toMatchObject({ name: 'SSDs', itemIds: ['item-10', 'item-1'], cheapest: { price: 5490, itemIds: ['item-10'] } })
      expect((await rejection(api.createCompareGroup({ name: 'x', itemIds: ['item-5', 'item-1'] }))).message).toMatch(/Shein/)
      expect((await rejection(api.createCompareGroup({ name: ' ', itemIds: ['item-1', 'item-2'] }))).status).toBe(400)
      expect((await rejection(api.createCompareGroup({ name: 'x', itemIds: ['item-1', 'nope'] }))).status).toBe(404)
      await api.deleteCompareGroup(g.id)
      expect((await api.listCompareGroups()).some((x) => x.id === g.id)).toBe(false)
    })

    it('ignores out-of-stock items when picking cheapest', async () => {
      // item-8 (out of stock, 399) vs item-5 (259)
      const g = await api.createCompareGroup({ name: 'Shein', itemIds: ['item-8', 'item-5'] })
      expect(g.cheapest).toEqual({ price: 259, itemIds: ['item-5'] })
    })
  })

  it('completes a started login after a while', async () => {
    expect((await api.startLogin('SHEIN')).status).toBe('LOGIN_IN_PROGRESS')
    expect((await api.verifySession('SHEIN')).status).toBe('LOGIN_IN_PROGRESS')
    advance(MOCK_LOGIN_DURATION_MS)
    const sessions = await api.listSessions()
    expect(sessions.find((s) => s.platform === 'SHEIN')).toMatchObject({ status: 'LOGGED_IN', lastVerifiedAt: expect.any(String) })
  })

  it('updates the schedule within limits', async () => {
    const s = await api.getSchedule()
    expect((await api.updateSchedule({ ...s, intervalHours: 4, saleMode: true })).saleMode).toBe(true)
    expect((await rejection(api.updateSchedule({ ...s, intervalHours: 2 }))).status).toBe(400)
  })
})
