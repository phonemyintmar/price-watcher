import type { ReactNode } from 'react'
import s from './Panel.module.css'
import { cx } from './cx'

/** A white sheet on the page. `title` renders an h2; `actions` sit to its right. */
export function Panel({
  title,
  actions,
  className,
  children,
}: {
  title?: ReactNode
  actions?: ReactNode
  className?: string
  children: ReactNode
}) {
  return (
    <section className={cx(s.panel, className)}>
      {(title || actions) && (
        <div className={s.head}>
          {title && <h2 className={s.title}>{title}</h2>}
          {actions}
        </div>
      )}
      {children}
    </section>
  )
}
