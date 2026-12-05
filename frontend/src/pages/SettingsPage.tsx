import { PlatformSessions } from '../features/settings/PlatformSessions'
import { ScheduleSettingsPanel } from '../features/settings/ScheduleForm'
import s from '../features/settings/Settings.module.css'
import { PageHeader } from '../ui'

export function SettingsPage() {
  return (
    <>
      <PageHeader title="Settings">Shop logins and how often prices are checked.</PageHeader>
      <div className={s.page}>
        <PlatformSessions />
        <ScheduleSettingsPanel />
      </div>
    </>
  )
}
