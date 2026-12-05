import { useState } from 'react'
import { useApi, useApiQuery, useHealthChanged } from '../api/hooks'
import type { HealthStatus, ItemHealth } from '../domain/types'
import s from '../features/health/Health.module.css'
import { HealthRow } from '../features/health/HealthRow'
import { RemovedListingPrompt } from '../features/health/RemovedListingPrompt'
import { Button, EmptyState, errorMessage, Loaded, PageHeader, Panel } from '../ui'

// Worst first; rows are sorted once on load so "Check now" doesn't make them jump around.
const SEVERITY: Record<HealthStatus, number> = { DEAD_LISTING: 0, PARSER_BROKEN: 1, STALE: 2, OK: 3 }

export function HealthPage() {
  const api = useApi()
  const query = useApiQuery((a) => a.listHealth(), [])
  const healthChanged = useHealthChanged()
  // Results of checks / keep made on this page, by item id, shown over the loaded list.
  const [updated, setUpdated] = useState<Record<string, ItemHealth>>({})
  const [deleted, setDeleted] = useState<string[]>([])
  const [checking, setChecking] = useState<string[]>([])
  const [checkingAll, setCheckingAll] = useState(false)
  const [error, setError] = useState<Error | null>(null)

  const apply = (results: ItemHealth[]) => {
    setUpdated((u) => ({ ...u, ...Object.fromEntries(results.map((h) => [h.item.id, h])) }))
    healthChanged()
  }

  const run = async (action: () => Promise<void>) => {
    setError(null)
    try {
      await action()
    } catch (err) {
      setError(err instanceof Error ? err : new Error(String(err)))
    }
  }

  const checkOne = (id: string) =>
    run(async () => {
      setChecking((ids) => [...ids, id])
      try {
        apply([await api.checkItemNow(id)])
      } finally {
        setChecking((ids) => ids.filter((x) => x !== id))
      }
    })

  const checkAll = () =>
    run(async () => {
      setCheckingAll(true)
      try {
        apply(await api.checkAllNow())
      } finally {
        setCheckingAll(false)
      }
    })

  return (
    <>
      <PageHeader
        title="Health"
        actions={
          <Button variant="primary" busy={checkingAll} disabled={!query.data} onClick={checkAll}>
            {checkingAll ? 'Checking all…' : 'Check all'}
          </Button>
        }
      >
        Items whose price checks are failing or out of date.
      </PageHeader>
      {error && (
        <p className={s.error} role="alert">
          {errorMessage(error)}
        </p>
      )}
      <Loaded query={query}>
        {(loaded) => {
          const rows = loaded
            .filter((h) => !deleted.includes(h.item.id))
            .sort((a, b) => SEVERITY[a.status] - SEVERITY[b.status])
            .map((h) => updated[h.item.id] ?? h)
          const count = (...statuses: HealthStatus[]) => rows.filter((h) => statuses.includes(h.status)).length
          const removed = rows.filter((h) => h.status === 'DEAD_LISTING' && !h.item.removalDismissed)

          return (
            <div className={s.page}>
              <dl className={s.summary}>
                <div className={s.OK}>
                  <dt>Healthy</dt>
                  <dd>{count('OK')}</dd>
                </div>
                <div className={s.STALE}>
                  <dt>Warning</dt>
                  <dd>{count('STALE')}</dd>
                </div>
                <div className={s.PARSER_BROKEN}>
                  <dt>Broken</dt>
                  <dd>{count('PARSER_BROKEN', 'DEAD_LISTING')}</dd>
                </div>
              </dl>

              {removed.map((h) => (
                <RemovedListingPrompt
                  key={h.item.id}
                  item={h.item}
                  onKeep={async () => {
                    const kept = await api.keepRemovedItem(h.item.id)
                    setUpdated((u) => ({ ...u, [kept.id]: { ...h, item: kept } }))
                    healthChanged()
                  }}
                  onDelete={async () => {
                    await api.deleteItem(h.item.id)
                    setDeleted((ids) => [...ids, h.item.id])
                    healthChanged()
                  }}
                />
              ))}

              <Panel title="All items">
                {rows.length === 0 ? (
                  <EmptyState title="Nothing to check yet">Add items to your watchlist and their checks show up here.</EmptyState>
                ) : (
                  <ul className={s.rows}>
                    {rows.map((h) => (
                      <HealthRow
                        key={h.item.id}
                        health={h}
                        checking={checkingAll || checking.includes(h.item.id)}
                        onCheck={() => checkOne(h.item.id)}
                      />
                    ))}
                  </ul>
                )}
              </Panel>
            </div>
          )
        }}
      </Loaded>
    </>
  )
}
