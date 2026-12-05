import { Route, Routes } from 'react-router'
import { AppShell } from './app/AppShell'
import { ComparePage } from './pages/ComparePage'
import { HealthPage } from './pages/HealthPage'
import { ItemDetailPage } from './pages/ItemDetailPage'
import { NotFoundPage } from './pages/NotFoundPage'
import { SettingsPage } from './pages/SettingsPage'
import { WatchlistPage } from './pages/WatchlistPage'

/** All routes. Needs a router (BrowserRouter in main.tsx, MemoryRouter in tests) and <ApiProvider>. */
export default function App() {
  return (
    <Routes>
      <Route element={<AppShell />}>
        <Route index element={<WatchlistPage />} />
        <Route path="items/:id" element={<ItemDetailPage />} />
        <Route path="compare" element={<ComparePage />} />
        <Route path="health" element={<HealthPage />} />
        <Route path="settings" element={<SettingsPage />} />
        <Route path="*" element={<NotFoundPage />} />
      </Route>
    </Routes>
  )
}
