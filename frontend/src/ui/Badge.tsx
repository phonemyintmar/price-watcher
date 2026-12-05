import type { ReactNode } from 'react'
import type { HealthStatus, Platform } from '../domain/types'
import s from './Badge.module.css'
import { cx } from './cx'
import { HEALTH_LABEL, PLATFORM_LABEL } from './labels'

export type BadgeTone = 'neutral' | 'ok' | 'warn' | 'error' | 'info' | 'deal'

export function Badge({ tone = 'neutral', children }: { tone?: BadgeTone; children: ReactNode }) {
  return <span className={cx(s.badge, s[tone])}>{children}</span>
}

export function PlatformBadge({ platform }: { platform: Platform }) {
  return <span className={cx(s.badge, s.platform, s[platform])}>{PLATFORM_LABEL[platform]}</span>
}

const HEALTH_TONE: Record<HealthStatus, BadgeTone> = {
  OK: 'ok',
  STALE: 'warn',
  PARSER_BROKEN: 'error',
  DEAD_LISTING: 'error',
}

export function HealthBadge({ status }: { status: HealthStatus }) {
  return <Badge tone={HEALTH_TONE[status]}>{HEALTH_LABEL[status]}</Badge>
}
