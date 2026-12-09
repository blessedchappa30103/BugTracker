import { useEffect, useState } from 'react'
import { Link, NavLink, Outlet, useLocation, useNavigate, useParams } from 'react-router-dom'
import { logout } from '../api/auth'
import { get } from '../api/client'
import type { Membership, Project } from '../api/types'
import { useSessionUser } from './RequireSession'
import { projectRoles, ResourceStatus, useAction, useResource } from './WorkspaceUI'

const navigationIcons = {
  overview: 'M3 3h10v10H3z M3 7h10 M7 7v6',
  bugs: 'M5 6h6v5a3 3 0 0 1-6 0z M6 6V4l2-2 2 2v2 M2 6l3 2 M14 6l-3 2 M2 10h3 M11 10h3 M3 14l2-2 M13 14l-2-2 M8 6v7',
  assignments: 'M3 3h5 M3 7h4 M3 11h3 M8 11h5 M10.5 8.5 13 11l-2.5 2.5',
  releases: 'M2.5 3h5l6 6-4.5 4.5-6-6z M5 5.5h.01',
  members: 'M10 5a2 2 0 1 1-4 0 2 2 0 0 1 4 0z M3.5 13v-1a4.5 4.5 0 0 1 9 0v1z',
  projects: 'M2 5V3h4l1.5 2H14v8H2z',
  admin: 'M8 2 13 4v4c0 3-2 5-5 6-3-1-5-3-5-6V4z M6 8l1.5 1.5L10 7',
} as const

interface NavigationItem {
  to: string
  label: string
  icon: keyof typeof navigationIcons
  end?: boolean
}

function WorkspaceLink({ to, label, icon, end }: NavigationItem) {
  return <NavLink to={to} end={end}>
    <svg width="16" height="16" viewBox="0 0 16 16" fill="none" stroke="currentColor"
      strokeWidth="1.5" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d={navigationIcons[icon]} />
    </svg>
    <span>{label}</span>
  </NavLink>
}

export function Workspace() {
  const user = useSessionUser()
  const navigate = useNavigate()
  const { pathname } = useLocation()
  const [area, selection, projectSection] = pathname.split('/').filter(Boolean)
  const currentId = area === 'projects' ? selection : undefined
  const base = currentId ? `/projects/${currentId}` : ''
  const admin = area === 'admin'
  const projects = useResource('workspace-projects', () => get<Project[]>('/api/projects'), pathname)
  const membership = useResource(`workspace-membership:${currentId ?? ''}`, () => currentId
    ? get<Membership>(`/api/projects/${currentId}/membership`).catch(() => null)
    : Promise.resolve(null), pathname)
  const project = projects.data?.find(item => item.id === currentId)
  const checkingRole = Boolean(currentId) && (membership.data === undefined || (!projects.data && projects.loading))
  const canAssign = project?.status === 'ACTIVE' && membership.data?.role === 'MANAGER'
  const [previousCanAssign, setPreviousCanAssign] = useState(false)
  useEffect(() => {
    if (currentId && !checkingRole) setPreviousCanAssign(canAssign)
  }, [currentId, checkingRole, canAssign])
  const reserveAssignment = checkingRole && previousCanAssign
  const action = useAction()
  const initials = user.fullName.trim().split(/\s+/).slice(0, 2).map(part => part[0]).join('').toUpperCase()
  const projectSections: Record<string, string> = {
    bugs: 'Баги', assignments: 'Назначения', releases: 'Релизы', members: 'Участники',
  }
  const section = admin
    ? (selection === 'users' ? 'Пользователи' : selection === 'projects' ? 'Все проекты' : 'Обзор')
    : currentId ? (projectSections[projectSection] ?? 'Обзор')
    : area === 'profile' ? 'Профиль' : 'Мои проекты'

  const mainLinks: NavigationItem[] = admin ? [
    { to: '/admin', label: 'Обзор', icon: 'overview', end: true },
    { to: '/admin/users', label: 'Пользователи', icon: 'members' },
    { to: '/admin/projects', label: 'Все проекты', icon: 'projects' },
  ] : currentId ? [
    { to: base, label: 'Обзор', icon: 'overview', end: true },
    { to: base + '/bugs', label: 'Баги', icon: 'bugs' },
    ...(canAssign ? [{ to: base + '/assignments', label: 'Назначения', icon: 'assignments' } as const] : []),
    { to: base + '/releases', label: 'Релизы', icon: 'releases' },
    { to: base + '/members', label: 'Участники', icon: 'members' },
  ] : []

  return <div className="workspace">
    <aside className="sidebar">
      <Link className="workspace-brand" to="/projects">BugTracker</Link>
      <div className="brand-accent" />
      <div className="workspace-picker">
        {admin ? <>
          <span className="workspace-picker-label">Система</span>
          <span>Администрирование</span>
        </> : <>
          <label className="workspace-picker-label" htmlFor="project-switch">Проект</label>
          <select id="project-switch" value={project?.id ?? ''} title={project?.name} disabled={!projects.data}
            onChange={event => navigate(`/projects/${event.target.value}`)}>
            <option value="" disabled>Выберите проект</option>
            {projects.data?.map(item => <option key={item.id} value={item.id}>{item.name}</option>)}
          </select>
          {projects.error && <ResourceStatus resource={projects} />}
        </>}
      </div>
      <nav className="sidebar-navigation" aria-label="Основная навигация">
        {mainLinks.length > 0 && <div className={`sidebar-links${currentId ? ' sidebar-links-project' : ''}${reserveAssignment ? ' sidebar-links-with-assignment' : ''}`}
          role="group" aria-label={admin ? 'Разделы администрирования' : 'Разделы проекта'}
          aria-busy={checkingRole}>
          {!checkingRole && mainLinks.map(item => <WorkspaceLink key={item.to} {...item} />)}
        </div>}
        <div className={`sidebar-links${mainLinks.length ? ' sidebar-links-context' : ''}`}
          role="group" aria-label="Рабочие области">
          <WorkspaceLink to="/projects" label="Мои проекты" icon="projects" end />
          {!admin && user.role === 'GLOBAL_ADMIN' &&
            <WorkspaceLink to="/admin" label="Администрирование" icon="admin" />}
        </div>
      </nav>
      <div className="sidebar-account">
        <Link to="/profile" className="identity" title={user.fullName}>
          <span className="avatar" aria-hidden="true">{initials}</span>
          <span className="identity-details">
            <span className="identity-name">{user.fullName}</span>
            <small>{checkingRole ? 'Роль уточняется…' : membership.data ? projectRoles[membership.data.role] : user.role}</small>
          </span>
        </Link>
        <button className="button sidebar-logout" disabled={action.pending}
          onClick={() => void action.run(logout, () => navigate('/login', { replace: true }))}>
          {action.pending ? 'Выходим…' : 'Выйти'}
        </button>
        {action.error && <p role="alert" className="error-message">{action.error}</p>}
      </div>
    </aside>
    <div className="workspace-main">
      <header className="topbar">
        <div className="workspace-location">
          <span className="workspace-location-context" title={project?.name}>
            {admin ? 'Администрирование' : project?.name ?? (currentId ? 'Проект' : 'BugTracker')}
          </span>
          <span aria-hidden="true">/</span>
          <span>{section}</span>
        </div>
        <Link className="avatar" to="/profile" aria-label="Профиль">{initials}</Link>
      </header>
      <main className="workspace-content"><Outlet context={user} /></main>
    </div>
  </div>
}

export interface ProjectContext {
  project: Project
  membership: Membership
  editable: boolean
  manager: boolean
  reload: () => void
}

export function ProjectRoute() {
  const { projectId = '' } = useParams()
  const { pathname } = useLocation()
  const path = `/api/projects/${projectId}`
  const resource = useResource(path + ':' + pathname, async () => {
    const [project, membership] = await Promise.all([get<Project>(path), get<Membership>(path + '/membership')])
    return { project, membership }
  })
  if (resource.error || !resource.data) return <ResourceStatus resource={resource} />
  const { project, membership } = resource.data
  const editable = project.status === 'ACTIVE' && membership.status === 'ACTIVE'
  return <>{!editable && <p className="notice">Архивный проект · только просмотр</p>}
    <Outlet context={{ project, membership, editable, manager: editable && membership.role === 'MANAGER', reload: resource.reload } satisfies ProjectContext} />
  </>
}
