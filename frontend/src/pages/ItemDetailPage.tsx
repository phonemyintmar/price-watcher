import { lazy, Suspense, useState } from 'react'
import { useNavigate, useParams } from 'react-router'
import { ApiError } from '../api/PriceWatcherApi'
import { useApi, useApiQuery } from '../api/hooks'
import type { HealthStatus, WatchedItem } from '../domain/types'
import { AlertRulesPanel } from '../features/alerts/AlertRulesPanel'
import { SnoozePanel } from '../features/alerts/SnoozePanel'
import { DealPanel } from '../features/items/Deal'
import s from '../features/items/ItemDetail.module.css'
import { ItemFlags } from '../features/items/ItemFlags'
import { TargetPriceEditor } from '../features/items/TargetPrice'
import {
  Badge,
  Button,
  ConfirmDialog,
  EmptyState,
  ErrorState,
  LinkButton,
  Loaded,
  Loading,
  PageHeader,
  Panel,
  PlatformBadge,
  PLATFORM_LABEL,
  Price,
  RelativeTime,
} from '../ui'

// Recharts is most of the bundle; load it only when a chart is shown.
const PriceChart = lazy(() => import('../features/items/PriceChart').then((m) => ({ default: m.PriceChart })))

const DAY_MS = 86_400_000
const RANGES = [
  { key: '30', label: '30 days', days: 30 },
  { key: '90', label: '90 days', days: 90 },
  { key: 'all', label: 'All', days: null },
] as const
type RangeKey = (typeof RANGES)[number]['key']

const back = { to: '/', label: 'Watchlist' }

export function ItemDetailPage() {
  const { id = '' } = useParams()
  // The health entry embeds the item, and its status (incl. stale) matches the Health page.
  const { data, error, reload } = useApiQuery((api) => api.getItemHealth(id), [id])

  if (error instanceof ApiError && error.status === 404) {
    return (
      <>
        <PageHeader title="Item not found" back={back} />
        <EmptyState title="This item isn't on your watchlist" action={<LinkButton to="/">Back to watchlist</LinkButton>}>
          It may have been deleted.
        </EmptyState>
      </>
    )
  }
  if (!data || data.item.id !== id) {
    return (
      <>
        <PageHeader title="Item" back={back} />
        {error ? <ErrorState error={error} onRetry={reload} /> : <Loading />}
      </>
    )
  }
  return <ItemDetail key={data.item.id} initial={data.item} health={data.status} />
}

// Mutations (target, snooze, mute) return the updated item, so it is kept in state rather than refetched.
// None of them change health, so the loaded status stays valid.
function ItemDetail({ initial, health }: { initial: WatchedItem; health: HealthStatus }) {
  const api = useApi()
  const navigate = useNavigate()
  const [item, setItem] = useState(initial)
  const [range, setRange] = useState<RangeKey>('90')
  const [confirmDelete, setConfirmDelete] = useState(false)
  const history = useApiQuery(
    (client) => {
      const days = RANGES.find((r) => r.key === range)?.days
      return client.getPriceHistory(item.id, days ? { from: new Date(Date.now() - days * DAY_MS).toISOString() } : {})
    },
    [item.id, range],
  )
  const deal = useApiQuery((client) => client.getDealAssessment(item.id), [item.id])

  return (
    <>
      <PageHeader
        title={item.title}
        back={back}
        actions={
          <>
            <LinkButton to={item.url} target="_blank" rel="noopener noreferrer">
              Open on {PLATFORM_LABEL[item.platform]}
              <span className="visually-hidden"> (opens in a new tab)</span>
            </LinkButton>
            <Button variant="danger" onClick={() => setConfirmDelete(true)}>
              Delete
            </Button>
          </>
        }
      >
        <span className={s.meta}>
          <PlatformBadge platform={item.platform} />
          {item.shop}
          {item.variant && <span>· {item.platform === 'SHEIN' ? 'Size' : 'Variant'} {item.variant}</span>}
        </span>
      </PageHeader>

      <div className={s.layout}>
        <div className={s.column}>
          <Panel>
            <div className={s.summary}>
              <Price
                price={item.currentPrice}
                original={item.originalPrice}
                size="lg"
                deal={deal.data?.verdict === 'REAL_DEAL'}
              />
              <span className={s.flags}>
                {item.inStock && <Badge tone="ok">In stock</Badge>}
                <ItemFlags item={item} health={health} />
              </span>
            </div>
            <TargetPriceEditor item={item} onSaved={setItem} />
            <p className={s.checked}>
              Last checked <RelativeTime value={item.lastCheckedAt} />
              {item.lastError && <span className={s.lastError}> · {item.lastError}</span>}
            </p>
            {item.notes && <p className={s.notes}>{item.notes}</p>}
          </Panel>

          <Panel
            title="Price history"
            actions={
              <div className={s.ranges} role="group" aria-label="Range">
                {RANGES.map((r) => (
                  <Button
                    key={r.key}
                    size="sm"
                    variant={range === r.key ? 'primary' : 'ghost'}
                    aria-pressed={range === r.key}
                    onClick={() => setRange(r.key)}
                  >
                    {r.label}
                  </Button>
                ))}
              </div>
            }
          >
            <Loaded query={history}>
              {(points) => (
                <Suspense fallback={<Loading label="Loading chart…" />}>
                  <PriceChart
                    history={points}
                    targetPrice={item.targetPrice}
                    allTimeLow={deal.data?.allTimeLow ?? null}
                    low30d={deal.data?.low30d ?? null}
                  />
                </Suspense>
              )}
            </Loaded>
          </Panel>
        </div>

        <div className={s.column}>
          <Loaded query={deal}>{(d) => <DealPanel deal={d} />}</Loaded>
          <AlertRulesPanel itemId={item.id} targetPrice={item.targetPrice} />
          <SnoozePanel item={item} onChange={setItem} />
        </div>
      </div>

      <ConfirmDialog
        open={confirmDelete}
        title="Stop watching this item?"
        confirmLabel="Delete"
        danger
        onConfirm={async () => {
          await api.deleteItem(item.id)
          navigate('/')
        }}
        onClose={() => setConfirmDelete(false)}
      >
        {item.title} and its price history will be deleted. This can't be undone.
      </ConfirmDialog>
    </>
  )
}
