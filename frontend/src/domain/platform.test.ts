import { describe, expect, it } from 'vitest'
import { detectPlatform } from './platform'

describe('detectPlatform', () => {
  it.each([
    ['https://www.lazada.co.th/products/foo-i123.html', 'LAZADA'],
    ['https://c.lazada.co.th/t/c.abc', 'LAZADA'],
    ['lazada.co.th/products/x', 'LAZADA'],
    ['https://shopee.co.th/Foo-i.1.2', 'SHOPEE'],
    ['https://s.shopee.co.th/AbCdE', 'SHOPEE'],
    ['  HTTPS://SHOPEE.CO.TH/x  ', 'SHOPEE'],
    ['https://th.shein.com/Tee-p-123.html', 'SHEIN'],
    ['https://m.shein.com/th/Tee-p-123.html', 'SHEIN'],
  ])('%s -> %s', (url, platform) => {
    expect(detectPlatform(url)).toBe(platform)
  })

  it.each([
    '',
    'not a url',
    'https://us.shein.com/Tee-p-1.html',
    'https://lazada.co.th.evil.com/x',
    'https://notshopee.co.th/x',
    'https://shopee.sg/x',
    'ftp://shopee.co.th/x',
    'javascript:alert(1)',
  ])('rejects %s', (url) => {
    expect(detectPlatform(url)).toBeNull()
  })
})
