import { useState } from 'react'
import { useApi, useApiQuery, useHealthChanged } from '../api/hooks'
import { PLATFORMS, type Platform, type WatchedItem } from '../domain/types'
import { AddItemDialog } from '../features/items/AddItemDialog'
import { WatchlistItem } from '../features/items/WatchlistItem'
import s from '../features/items/Items.module.css'
import { filterAndSort, SORT_LABEL, type SortKey, type WatchlistRow } from '../features/items/items'
import { Button, ConfirmDialog, EmptyState, Loaded, PageHeader, PLATFORM_LABEL, SelectField, TextField } from '../ui'

export function WatchlistPage() {
  const api = useApi()
  const healthChanged = useHealthChanged()
  // The health list embeds every item plus its status (incl. stale), so it doubles as the item list.
  const query = useApiQuery(async (client): Promise<WatchlistRow[]> => {
    // Verdicts are optional: if they fail to load, the pills are just hidden.
    const [health, deals] = await Promise.all([client.listHealth(), client.listDealAssessments().catch(() => [])])
    const dealFor = new Map(deals.map((d) => [d.itemId, d]))
    return health.map((h) => ({ item: h.item, health: h.status, deal: dealFor.get(h.item.id) ?? null }))
  }, [])
  const [platform, setPlatform] = useState<Platform | ''>('')
  const [search, setSearch] = useState('')
  const [sort, setSort] = useState<SortKey>('target')
  const [adding, setAdding] = useState(false)
  const [deleting, setDeleting] = useState<WatchedItem | null>(null)

  const addButton = (
    <Button variant="primary" onClick={() => setAdding(true)}>
      Add item
    </Button>
  )

  return (
    <>
      <PageHeader title="Watchlist" actions={addButton}>
        Every product you're watching, with today's price.
      </PageHeader>
      <Loaded query={query}>
        {(rows) => {
          if (rows.length === 0) {
            return (
              <EmptyState title="Nothing on your watchlist yet" action={addButton}>
                Paste a Lazada, Shopee or Shein link to start tracking its price.
              </EmptyState>
            )
          }
          const shown = filterAndSort(rows, { platform, search, sort })
          return (
            <>
              <div className={s.toolbar}>
                <TextField
                  label="Search"
                  type="search"
                  placeholder="Title, shop or size"
                  value={search}
                  onChange={(e) => setSearch(e.target.value)}
                />
                <SelectField label="Platform" value={platform} onChange={(e) => setPlatform(e.target.value as Platform | '')}>
                  <option value="">All platforms</option>
                  {PLATFORMS.map((p) => (
                    <option key={p} value={p}>
                      {PLATFORM_LABEL[p]}
                    </option>
                  ))}
                </SelectField>
                <SelectField label="Sort by" value={sort} onChange={(e) => setSort(e.target.value as SortKey)}>
                  {(Object.keys(SORT_LABEL) as SortKey[]).map((key) => (
                    <option key={key} value={key}>
                      {SORT_LABEL[key]}
                    </option>
                  ))}
                </SelectField>
              </div>
              {shown.length === 0 ? (
                <EmptyState
                  title="No items match"
                  action={
                    <Button
                      size="sm"
                      onClick={() => {
                        setSearch('')
                        setPlatform('')
                      }}
                    >
                      Clear filters
                    </Button>
                  }
                />
              ) : (
                <>
                  <p className={s.count} role="status">
                    {shown.length === rows.length ? `${rows.length} items` : `${shown.length} of ${rows.length} items`}
                  </p>
                  <ul className={s.list}>
                    {shown.map((row) => (
                      <WatchlistItem key={row.item.id} row={row} onDelete={() => setDeleting(row.item)} />
                    ))}
                  </ul>
                </>
              )}
            </>
          )
        }}
      </Loaded>
      {adding && (
        <AddItemDialog
          onClose={() => setAdding(false)}
          onAdded={() => {
            setAdding(false)
            query.reload()
            healthChanged()
          }}
        />
      )}
      <ConfirmDialog
        open={deleting !== null}
        title="Stop watching this item?"
        confirmLabel="Delete"
        danger
        onConfirm={async () => {
          await api.deleteItem(deleting!.id)
          query.reload()
          healthChanged()
        }}
        onClose={() => setDeleting(null)}
      >
        {deleting?.title} and its price history will be deleted. This can't be undone.
      </ConfirmDialog>
    </>
  )
}
