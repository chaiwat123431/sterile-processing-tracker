import { useQuery } from '@tanstack/react-query'
import { Navigate, Route, Routes } from 'react-router'
import { sessionQuery } from './api/session.ts'
import type { User } from './api/types.ts'
import { QueryResult } from './components/errors.tsx'
import { Layout } from './components/Layout.tsx'
import { InspectionPage } from './pages/InspectionPage.tsx'
import { IssuePage } from './pages/IssuePage.tsx'
import { LoginPage } from './pages/LoginPage.tsx'
import { NotFoundPage } from './pages/NotFoundPage.tsx'
import { OverviewPage } from './pages/OverviewPage.tsx'
import { RecallReportPage } from './pages/RecallReportPage.tsx'
import { RecallsPage } from './pages/RecallsPage.tsx'
import { SetPage } from './pages/SetPage.tsx'
import { SetsPage } from './pages/SetsPage.tsx'
import { SterilizerLoadPage } from './pages/SterilizerLoadPage.tsx'
import { SterilizerLoadsPage } from './pages/SterilizerLoadsPage.tsx'
import { WasherLoadPage } from './pages/WasherLoadPage.tsx'
import { WasherLoadsPage } from './pages/WasherLoadsPage.tsx'

export function App() {
  const session = useQuery(sessionQuery)

  if (!session.data) {
    return <QueryResult query={session}>{() => null}</QueryResult>
  }
  // The login page replaces the content but keeps the URL, so login leads back to it.
  const { user, expired } = session.data
  return user ? <Pages user={user} /> : <LoginPage expired={expired} />
}

function Pages({ user }: { user: User }) {
  return (
    <Routes>
      <Route element={<Layout user={user} />}>
        <Route index element={<Navigate to="/overview" replace />} />
        <Route path="overview" element={<OverviewPage />} />
        <Route path="sets" element={<SetsPage />} />
        <Route path="sets/:barcode" element={<SetPage />} />
        <Route path="washer-loads" element={<WasherLoadsPage />} />
        <Route path="washer-loads/:id" element={<WasherLoadPage />} />
        <Route path="inspection" element={<InspectionPage />} />
        <Route path="sterilizer-loads" element={<SterilizerLoadsPage />} />
        <Route path="sterilizer-loads/:id" element={<SterilizerLoadPage />} />
        <Route path="sterilizer-loads/:id/recall" element={<RecallReportPage />} />
        <Route path="recalls" element={<RecallsPage />} />
        <Route path="issue" element={<IssuePage />} />
        <Route path="*" element={<NotFoundPage />} />
      </Route>
    </Routes>
  )
}
