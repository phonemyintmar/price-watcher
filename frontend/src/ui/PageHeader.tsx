import type { ReactNode } from 'react'
import { Link } from 'react-router'
import s from './PageHeader.module.css'

/** Page title (the page's only h1), optional back link, description and actions. */
export function PageHeader({
  title,
  back,
  actions,
  children,
}: {
  title: ReactNode
  back?: { to: string; label: string }
  actions?: ReactNode
  children?: ReactNode
}) {
  return (
    <header className={s.header}>
      {back && (
        <Link className={s.back} to={back.to}>
          ‹ {back.label}
        </Link>
      )}
      <h1 className={s.title}>{title}</h1>
      {children && <p className={s.sub}>{children}</p>}
      {actions && <div className={s.actions}>{actions}</div>}
    </header>
  )
}
