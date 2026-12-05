import { useLocation } from 'react-router'
import { EmptyState, LinkButton, PageHeader } from '../ui'

export function NotFoundPage() {
  const { pathname } = useLocation()
  return (
    <>
      <PageHeader title="Page not found" />
      <EmptyState
        title={`Nothing lives at ${pathname}`}
        action={
          <LinkButton to="/" variant="primary">
            Go to watchlist
          </LinkButton>
        }
      >
        The link may be old, or the item was deleted.
      </EmptyState>
    </>
  )
}
