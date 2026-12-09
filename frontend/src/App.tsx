import { Navigate, Outlet, Route, Routes } from 'react-router-dom'
import { AuthLayout } from './components/AuthLayout'
import { RequireSession } from './components/RequireSession'
import { ProjectRoute, Workspace } from './components/Workspace'
import { LoginPage } from './pages/LoginPage'
import { RegisterPage } from './pages/RegisterPage'
import { SuccessPage } from './pages/SuccessPage'
import { ProjectListPage } from './pages/ProjectListPage'
import { MembersPage, ProjectDashboard } from './pages/ProjectPages'
import { AdminOverview, AdminProjects, AdminRoute, AdminUsers } from './pages/AdminPages'
import { BugsPage, AssignmentsPage } from './pages/BugsPage'
import { BugPage } from './pages/BugPage'
import { ReleasePage, ReleasesPage } from './pages/ReleasePages'
import { ProfilePage } from './pages/ProfilePage'

export default function App() {
  return <Routes>
    <Route element={<AuthLayout><Outlet /></AuthLayout>}>
      <Route path="/login" element={<LoginPage />} />
      <Route path="/register" element={<RegisterPage />} />
      <Route path="/success" element={<SuccessPage />} />
    </Route>
    <Route element={<RequireSession />}>
      <Route element={<Workspace />}>
        <Route index element={<Navigate to="/projects" replace />} />
        <Route path="profile" element={<ProfilePage />} />
        <Route path="projects" element={<ProjectListPage />} />
        <Route path="projects/:projectId" element={<ProjectRoute />}>
          <Route index element={<ProjectDashboard />} />
          <Route path="members" element={<MembersPage />} />
          <Route path="bugs" element={<BugsPage />} />
          <Route path="bugs/:bugId" element={<BugPage />} />
          <Route path="assignments" element={<AssignmentsPage />} />
          <Route path="releases" element={<ReleasesPage />} />
          <Route path="releases/:releaseId" element={<ReleasePage />} />
        </Route>
        <Route path="admin" element={<AdminRoute />}>
          <Route index element={<AdminOverview />} />
          <Route path="users" element={<AdminUsers />} />
          <Route path="projects" element={<AdminProjects />} />
        </Route>
      </Route>
    </Route>
    <Route path="*" element={<Navigate to="/projects" replace />} />
  </Routes>
}
