import { useState, type CSSProperties } from 'react'
import type { Platform } from '../domain/types'
import s from './ItemImage.module.css'
import { cx } from './cx'

/** Product photo, or platform-tinted initials when there is no image (seed items have none) or it fails. */
export function ItemImage({
  src,
  title,
  platform,
  size = 56,
}: {
  src: string | null
  title: string
  platform: Platform
  size?: number
}) {
  const [failed, setFailed] = useState(false)
  const style = { '--size': `${size}px` } as CSSProperties
  // Decorative: the title is always shown next to it.
  if (src && !failed) {
    return <img className={s.image} style={style} src={src} alt="" loading="lazy" onError={() => setFailed(true)} />
  }
  const initials = title
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((word) => Array.from(word)[0])
    .join('')
    .toUpperCase()
  return (
    <span className={cx(s.image, s.initials, s[platform])} style={style} aria-hidden="true">
      {initials || '?'}
    </span>
  )
}
