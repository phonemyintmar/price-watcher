import type { Platform } from './types'

// Thai storefronts only; subdomains cover short links (c.lazada.co.th, s.shopee.co.th).
const SUFFIXES: [string, Platform][] = [
  ['lazada.co.th', 'LAZADA'],
  ['shopee.co.th', 'SHOPEE'],
]
// shein.com serves every country, so only the Thai and mobile hosts are accepted.
const SHEIN_HOSTS = new Set(['th.shein.com', 'm.shein.com'])

/** Which platform a pasted product URL belongs to, or null if unsupported/invalid. */
export function detectPlatform(input: string): Platform | null {
  const raw = input.trim()
  let url: URL
  try {
    url = new URL(/^[a-z][a-z\d+.-]*:/i.test(raw) ? raw : `https://${raw}`)
  } catch {
    return null
  }
  if (url.protocol !== 'https:' && url.protocol !== 'http:') return null
  const host = url.hostname.toLowerCase().replace(/^www\./, '')
  for (const [suffix, platform] of SUFFIXES) {
    if (host === suffix || host.endsWith(`.${suffix}`)) return platform
  }
  return SHEIN_HOSTS.has(host) ? 'SHEIN' : null
}
