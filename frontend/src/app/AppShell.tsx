import { useState } from 'react'
import { Link, NavLink, Outlet, useLocation } from 'react-router'
import { HealthChangedContext, useApi, useApiQuery } from '../api/hooks'
import { needsAttention } from '../domain/health'
import { ConfirmDialog } from '../ui'
import s from './AppShell.module.css'

const NAV = [
  { to: '/', label: 'Watchlist', end: true },
  { to: '/compare', label: 'Compare' },
  { to: '/health', label: 'Health' },
  { to: '/settings', label: 'Settings' },
]

export function AppShell() {
  const api = useApi()
  const { pathname } = useLocation()
  // Bumped by "reset mock data" to remount the page so it refetches.
  const [resets, setResets] = useState(0)
  // Refetch on navigation, and when a page signals a health change (HealthChangedContext).
  const health = useApiQuery((a) => a.listHealth(), [pathname, resets])
  const attention = health.data?.filter(needsAttention).length ?? 0

  return (
    <div className={s.shell}>
      <header className={s.header}>
        <div className={s.headerInner}>
          <Link to="/" className={s.brand}>
            Price Watcher
          </Link>
          <nav className={s.nav} aria-label="Main">
            {NAV.map(({ to, label, end }) => (
              <NavLink key={to} to={to} end={end} className={({ isActive }) => (isActive ? s.active : undefined)}>
                {label}{' '}
                {to === '/health' && attention > 0 && (
                  <>
                    <span className={s.count} aria-hidden="true">
                      {attention}
                    </span>
                    <span className="visually-hidden">{`${attention} ${attention === 1 ? 'item needs' : 'items need'} attention`}</span>
                  </>
                )}
              </NavLink>
            ))}
          </nav>
          {api.reset && (
            <MockDataBadge
              onReset={() => {
                api.reset?.()
                setResets((r) => r + 1)
              }}
            />
          )}
        </div>
      </header>
      <main className={s.main} key={resets}>
        <HealthChangedContext value={health.reload}>
          <Outlet />
        </HealthChangedContext>
      </main>
    </div>
  )
}

function MockDataBadge({ onReset }: { onReset: () => void }) {
  const [confirming, setConfirming] = useState(false)
  return (
    <>
      <button type="button" className={s.mock} onClick={() => setConfirming(true)} title="Using sample data stored in this browser">
        Mock data
      </button>
      <ConfirmDialog
        open={confirming}
        title="Reset mock data?"
        confirmLabel="Reset data"
        danger
        onConfirm={onReset}
        onClose={() => setConfirming(false)}
      >
        Every item, rule and setting in this browser goes back to the sample data. Your changes are lost.
      </ConfirmDialog>
    </>
  )
}
