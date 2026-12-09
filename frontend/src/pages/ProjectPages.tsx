import { useState } from 'react'
import { Link, useOutletContext } from 'react-router-dom'
import { get, mutate } from '../api/client'
import type { Bug, Membership, Project, ProjectData, ProjectRole, Release } from '../api/types'
import type { ProjectContext } from '../components/Workspace'
import {
  Badge, bugStatuses, Card, date, ExternalLink, field, Form, Options, PageHeading,
  projectRoles, ResourceStatus, shortId, useResource,
} from '../components/WorkspaceUI'

export function ProjectForm({ project, onSave, after }: {
  project?: Project
  onSave: (data: ProjectData) => Promise<unknown>
  after: () => void
}) {
  return <Form label={project ? 'Сохранить проект' : 'Создать проект'} after={after} onSave={data => onSave({
    name: field(data, 'name'), description: field(data, 'description'), repositoryUrl: field(data, 'repositoryUrl') || null,
  })}>
    <label>Название<input name="name" defaultValue={project?.name} maxLength={255} required /></label>
    <label>Описание<textarea name="description" defaultValue={project?.description} maxLength={255} required /></label>
    <label>Репозиторий<input type="url" name="repositoryUrl" defaultValue={project?.repositoryUrl ?? ''} maxLength={255} /></label>
  </Form>
}

export function ProjectDashboard() {
  const { project, membership, manager, reload } = useOutletContext<ProjectContext>()
  const [editing, setEditing] = useState(false)
  const path = `/api/projects/${project.id}`
  const bugs = useResource(path + '/bugs', () => get<Bug[]>(path + '/bugs'))
  const releases = useResource(path + '/releases', () => get<Release[]>(path + '/releases'))
  const latest = bugs.data?.slice().sort((a, b) => Date.parse(b.createdAt) - Date.parse(a.createdAt)).slice(0, 5)
  const upcoming = releases.data?.filter(release => release.status === 'PLANNED' && release.plannedDate)
    .sort((a, b) => Date.parse(a.plannedDate!) - Date.parse(b.plannedDate!))[0]
  return <>
    <PageHeading title="Обзор проекта" description={`Сводка по багам и релизам проекта ${project.name}`}>
      {manager && <button className="button" onClick={() => setEditing(!editing)}>{editing ? 'Закрыть форму' : 'Редактировать проект'}</button>}
    </PageHeading>
    <ResourceStatus resource={bugs} />
    <div className="stats">{bugs.data && Object.entries(bugStatuses).map(([status, label]) => {
      const count = bugs.data!.filter(bug => bug.status === status).length
      const maximum = Math.max(1, bugs.data!.length)
      return <Card className={`stat stat-${status.toLowerCase()}`} key={status}><Badge value={status} /><strong aria-label={label}>{count}</strong>
        <progress value={count} max={maximum} aria-label={label} /></Card>
    })}</div>
    {editing && manager && <Card title="Редактирование проекта"><ProjectForm project={project}
      onSave={data => mutate(path, 'PUT', data)} after={() => { setEditing(false); reload() }} /></Card>}
    <div className="dashboard-columns">
      <Card>
        <div className="card-heading"><h2>Последние баги</h2><Link to="bugs">Все баги →</Link></div>
        {latest?.length === 0 && <p className="muted">В проекте пока нет багов.</p>}
        {!!latest?.length && <div className="table-scroll"><table>
          <thead><tr><th>ID</th><th>Название</th><th>Приоритет</th><th>Статус</th></tr></thead>
          <tbody>{latest.map(bug => <tr key={bug.id}><td><Link to={`bugs/${bug.id}`}>{shortId(bug.id)}</Link></td>
            <td><Link to={`bugs/${bug.id}`}>{bug.title}</Link></td><td><Badge value={bug.priority} /></td><td><Badge value={bug.status} /></td></tr>)}</tbody>
        </table></div>}
      </Card>
      <div className="stack">
        <Card title="Ближайший релиз">
          <ResourceStatus resource={releases} />
          {upcoming ? <><Badge value={upcoming.status} /><p><strong>{upcoming.version} · {upcoming.name}</strong></p>
            <p className="muted">{date(upcoming.plannedDate)}</p><Link to={`releases/${upcoming.id}`}>Открыть релиз →</Link></>
            : releases.data && <p className="muted">Нет запланированных релизов с датой.</p>}
        </Card>
        <Card title={project.name}><p className="preserve">{project.description}</p><dl className="facts">
          <div><dt>Статус</dt><dd><Badge value={project.status} /></dd></div>
          <div><dt>Ваша роль</dt><dd><Badge value={membership.role} /></dd></div>
          <div><dt>Создан</dt><dd>{date(project.createdAt)}</dd></div>
          {project.archivedAt && <div><dt>Архивирован</dt><dd>{date(project.archivedAt)}</dd></div>}
          {project.repositoryUrl && <div><dt>Репозиторий</dt><dd><ExternalLink url={project.repositoryUrl} /></dd></div>}
        </dl></Card>
      </div>
    </div>
  </>
}

const memberRoles = { DEVELOPER: projectRoles.DEVELOPER, TESTER: projectRoles.TESTER }
const uuid = '[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}'

export function MembersPage() {
  const { project, manager } = useOutletContext<ProjectContext>()
  const path = `/api/projects/${project.id}/members`
  const resource = useResource(path, () => get<Membership[]>(path))
  const [adding, setAdding] = useState(false)
  const [editing, setEditing] = useState('')
  const [query, setQuery] = useState('')
  const [role, setRole] = useState('')
  const [status, setStatus] = useState('')
  const matches = resource.data?.filter(item => (!status || item.status === status) && (!role || item.role === role)
    && `${item.userFullName} ${item.userId}`.toLocaleLowerCase().includes(query.trim().toLocaleLowerCase()))
  const active = resource.data?.filter(item => item.status === 'ACTIVE')
  const save = (userId: string, role: ProjectRole, status: Membership['status']) => mutate(path, 'PUT', { userId, role, status })

  return <>
    <PageHeading title="Участники проекта" description={project.name}>
      {manager && <button className="button solid" onClick={() => setAdding(!adding)}>{adding ? 'Закрыть форму' : 'Добавить участника'}</button>}
    </PageHeading>
    <ResourceStatus resource={resource} />
    {active && <div className="stats"><Card className="stat">Активных участников<strong>{active.length}</strong></Card>
      <Card className="stat">Тестировщики<strong>{active.filter(item => item.role === 'TESTER').length}</strong></Card>
      <Card className="stat">Разработчики<strong>{active.filter(item => item.role === 'DEVELOPER').length}</strong></Card></div>}
    {adding && manager && <Card title="Добавить участника">
      <p className="muted">Введите ID пользователя из его профиля или из панели администратора.</p>
      <Form label="Добавить участника" onSave={data => save(field(data, 'userId'), field(data, 'role') as ProjectRole, 'ACTIVE')}
        after={() => { setAdding(false); resource.reload() }}>
        <label>ID пользователя<input name="userId" pattern={uuid} required /></label>
        <label>Проектная роль<select name="role"><Options values={memberRoles} /></select></label>
      </Form>
    </Card>}
    <div className="filters panel">
      <label>Поиск<input type="search" placeholder="Имя или ID" value={query} onChange={event => setQuery(event.target.value)} /></label>
      <label>Роль<select value={role} onChange={event => setRole(event.target.value)}><option value="">Все роли</option><Options values={projectRoles} /></select></label>
      <label>Статус<select value={status} onChange={event => setStatus(event.target.value)}><option value="">Все</option><option value="ACTIVE">Активные</option><option value="INACTIVE">Неактивные</option></select></label>
    </div>
    {matches && <Card title="Участники">{matches.length === 0 ? <p className="muted">Участники не найдены.</p> : <div className="table-scroll"><table>
      <thead><tr><th>Участник</th><th>Роль</th><th>Дата вступления</th><th>Статус</th>{manager && <th>Действия</th>}</tr></thead>
      <tbody>{matches.map(member => <tr key={member.id}>
        <td><strong>{member.userFullName}</strong><br /><code>{member.userId}</code></td>
        <td><Badge value={member.role} /></td><td>{date(member.joinedAt)}</td><td><Badge value={member.status} /></td>
        {manager && <td>{member.status === 'ACTIVE' && member.role !== 'MANAGER' && <>
          <button className="button" onClick={() => setEditing(editing === member.id ? '' : member.id)}>Изменить участие</button>
          {editing === member.id && <Form after={() => { setEditing(''); resource.reload() }} onSave={data =>
            field(data, 'membershipStatus') === 'INACTIVE'
              ? save(member.userId, member.role, 'INACTIVE')
              : save(member.userId, field(data, 'role') as ProjectRole, 'ACTIVE')}>
            <label>Роль<select name="role" defaultValue={member.role}><Options values={memberRoles} /></select></label>
            <label>Членство<select name="membershipStatus"><option value="ACTIVE">Активное</option><option value="INACTIVE">Деактивировать</option></select></label>
          </Form>}
        </>}</td>}
      </tr>)}</tbody>
    </table></div>}</Card>}
  </>
}
