import { useState } from 'react'
import type { CompareGroupInput } from '../api/PriceWatcherApi'
import { useApi, useApiQuery } from '../api/hooks'
import type { CompareGroupView } from '../domain/types'
import { CompareGroupCard } from '../features/compare/CompareGroupCard'
import s from '../features/compare/Compare.module.css'
import { GroupDialog } from '../features/compare/GroupDialog'
import { Button, ConfirmDialog, EmptyState, Loaded, PageHeader } from '../ui'

export function ComparePage() {
  const api = useApi()
  const query = useApiQuery((a) => Promise.all([a.listCompareGroups(), a.listItems()]), [])
  // 'new' = creating a group; a group = editing it.
  const [editing, setEditing] = useState<CompareGroupView | 'new' | null>(null)
  const [deleting, setDeleting] = useState<CompareGroupView | null>(null)

  const save = async (input: CompareGroupInput) => {
    if (editing === 'new') await api.createCompareGroup(input)
    else if (editing) await api.updateCompareGroup(editing.id, input)
    setEditing(null)
    query.reload()
  }

  const newGroup = (
    <Button variant="primary" onClick={() => setEditing('new')} disabled={!query.data}>
      New group
    </Button>
  )

  return (
    <>
      <PageHeader title="Compare" actions={newGroup}>
        Group the same product across shops and see which is cheapest.
      </PageHeader>
      <Loaded query={query}>
        {([groups, items]) => (
          <>
            {groups.length === 0 ? (
              <EmptyState title="No compare groups yet" action={newGroup}>
                Link the same product from Lazada, Shopee or Shein to see where it's cheapest right now.
              </EmptyState>
            ) : (
              <div className={s.groups}>
                {groups.map((group) => (
                  <CompareGroupCard
                    key={group.id}
                    group={group}
                    items={items}
                    onEdit={() => setEditing(group)}
                    onDelete={() => setDeleting(group)}
                  />
                ))}
              </div>
            )}
            {editing && (
              <GroupDialog
                group={editing === 'new' ? null : editing}
                items={items}
                onSave={save}
                onClose={() => setEditing(null)}
              />
            )}
          </>
        )}
      </Loaded>
      <ConfirmDialog
        open={!!deleting}
        title={`Delete "${deleting?.name}"?`}
        confirmLabel="Delete group"
        danger
        onConfirm={async () => {
          if (deleting) await api.deleteCompareGroup(deleting.id)
          query.reload()
        }}
        onClose={() => setDeleting(null)}
      >
        The items stay on your watchlist; only the link between them is removed.
      </ConfirmDialog>
    </>
  )
}
