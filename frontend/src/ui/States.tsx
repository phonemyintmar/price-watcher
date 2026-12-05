import type { ReactNode } from 'react'
import type { QueryState } from '../api/hooks'
import { Button } from './Button'
import s from './States.module.css'
import { cx } from './cx'
import { errorMessage } from './format'

export function Loading({ label = 'Loading…' }: { label?: string }) {
  return (
    <div className={s.loading} role="status">
      <span className={s.tag} aria-hidden="true" />
      {label}
    </div>
  )
}

/** Nothing to show yet: say what's missing and offer the action that fixes it. */
export function EmptyState({ title, children, action }: { title: string; children?: ReactNode; action?: ReactNode }) {
  return (
    <div className={s.state}>
      <p className={s.title}>{title}</p>
      {children && <p>{children}</p>}
      {action}
    </div>
  )
}

export function ErrorState({ error, onRetry }: { error: Error; onRetry?: () => void }) {
  return (
    <div className={cx(s.state, s.error)} role="alert">
      <p className={s.title}>Couldn't load this</p>
      <p>{errorMessage(error)}</p>
      {onRetry && (
        <Button size="sm" onClick={onRetry}>
          Try again
        </Button>
      )}
    </div>
  )
}

/** Renders a useApiQuery result: loading first time, error with retry, otherwise `children(data)`. */
export function Loaded<T>({ query, children }: { query: QueryState<T>; children: (data: T) => ReactNode }) {
  const { data, error, reload } = query
  if (data === undefined) return error ? <ErrorState error={error} onRetry={reload} /> : <Loading />
  return (
    <>
      {error && <ErrorState error={error} onRetry={reload} />}
      {children(data)}
    </>
  )
}
