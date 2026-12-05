import { useEffect, useEffectEvent, useState } from 'react'
import { useApi, useApiQuery } from '../../api/hooks'
import type { Platform, PlatformSession, SessionStatus } from '../../domain/types'
import { Badge, Button, cx, errorMessage, Loaded, Panel, PLATFORM_LABEL, RelativeTime, type BadgeTone } from '../../ui'
import s from './Settings.module.css'

/** While a login is in progress, refresh statuses this often so the card flips when the user is done. */
export const LOGIN_POLL_MS = 2_000

const STATUS: Record<SessionStatus, { label: string; tone: BadgeTone }> = {
  LOGGED_IN: { label: 'Logged in', tone: 'ok' },
  EXPIRED: { label: 'Expired', tone: 'warn' },
  NOT_LOGGED_IN: { label: 'Not logged in', tone: 'neutral' },
  LOGIN_IN_PROGRESS: { label: 'Login in progress', tone: 'info' },
}

export function PlatformSessions() {
  const api = useApi()
  const query = useApiQuery((a) => a.listSessions(), [])
  // Action results, valid only until the next fetch arrives (a newer list then wins).
  const [latest, setLatest] = useState<{ for?: PlatformSession[]; sessions: Partial<Record<Platform, PlatformSession>> }>({
    sessions: {},
  })
  const [busy, setBusy] = useState<Platform | null>(null)
  const [error, setError] = useState<Error | null>(null)

  const sessions = query.data?.map((x) => (latest.for === query.data && latest.sessions[x.platform]) || x)
  const loginRunning = !!sessions?.some((x) => x.status === 'LOGIN_IN_PROGRESS')
  const poll = useEffectEvent(() => query.reload())

  useEffect(() => {
    if (!loginRunning) return
    const timer = setInterval(poll, LOGIN_POLL_MS)
    return () => clearInterval(timer)
  }, [loginRunning])

  const run = async (platform: Platform, action: (p: Platform) => Promise<PlatformSession>) => {
    setBusy(platform)
    setError(null)
    try {
      const session = await action(platform)
      setLatest((l) => ({
        for: query.data,
        sessions: { ...(l.for === query.data ? l.sessions : {}), [platform]: session },
      }))
    } catch (err) {
      setError(err instanceof Error ? err : new Error(String(err)))
    } finally {
      setBusy(null)
    }
  }

  return (
    <Panel title="Shop logins">
      <p className={s.intro}>
        Some prices only show to logged-in shoppers. <strong>Open login browser</strong> opens a browser window on the
        computer running the backend; log in there by hand once. The backend keeps that browser profile and reuses it for
        every check, so you only do this again when a session expires.
      </p>
      {error && (
        <p className={s.error} role="alert">
          {errorMessage(error)}
        </p>
      )}
      <Loaded query={query}>
        {() => (
          <div className={s.sessions}>
            {sessions?.map((session) => {
              const { label, tone } = STATUS[session.status]
              const inProgress = session.status === 'LOGIN_IN_PROGRESS'
              const name = PLATFORM_LABEL[session.platform]
              return (
                <article key={session.platform} className={cx(s.session, s[session.platform])} aria-label={name}>
                  <div className={s.sessionHead}>
                    <h3>{name}</h3>
                    <Badge tone={tone}>{label}</Badge>
                  </div>
                  <dl className={s.facts}>
                    <dt>Account</dt>
                    <dd>{session.accountLabel ?? 'None'}</dd>
                    <dt>Last verified</dt>
                    <dd>
                      <RelativeTime value={session.lastVerifiedAt} />
                    </dd>
                  </dl>
                  {inProgress && (
                    <p className={s.waiting} role="status">
                      Finish logging in in the browser window on the backend machine. This card updates by itself.
                    </p>
                  )}
                  <div className={s.sessionActions}>
                    <Button
                      size="sm"
                      variant={session.status === 'LOGGED_IN' || inProgress ? 'secondary' : 'primary'}
                      busy={busy === session.platform}
                      disabled={inProgress}
                      onClick={() => run(session.platform, (p) => api.startLogin(p))}
                    >
                      Open login browser
                    </Button>
                    <Button
                      size="sm"
                      variant="ghost"
                      disabled={busy === session.platform}
                      onClick={() => run(session.platform, (p) => api.verifySession(p))}
                    >
                      Verify session
                    </Button>
                  </div>
                </article>
              )
            })}
          </div>
        )}
      </Loaded>
    </Panel>
  )
}
