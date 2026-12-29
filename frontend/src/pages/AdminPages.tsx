import { useState } from 'react'
import { Link, Navigate, Outlet } from 'react-router-dom'
import { get, mutate } from '../api/client'
import type { AdminUser, Project, SystemRole } from '../api/types'
import { useSessionUser } from '../components/RequireSession'
import { Badge, Card, date, field, Form, MAX_SEARCH_LENGTH, Options, PageHeading, ResourceStatus, useAction, useResource } from '../components/WorkspaceUI'
import { ProjectForm } from './ProjectPages'
import { rejectMultilineNamePaste, validateFullName } from '../validation'

export function AdminRoute() {
  const user = useSessionUser()
  return user.role === 'GLOBAL_ADMIN' ? <Outlet context={user} /> : <Navigate to="/projects" replace />
}

const adminProjects = () => get<Project[]>('/api/admin/projects')
const adminUsers = () => get<AdminUser[]>('/api/users')
const systemRoles = { USER: 'USER', GLOBAL_ADMIN: 'GLOBAL_ADMIN' }

export function AdminOverview() {
  const projects = useResource('admin-projects', adminProjects)
  const users = useResource('admin-users', adminUsers)
  return <>
    <PageHeading title="Администрирование системы" description="Управление проектами и учётными записями" />
    <ResourceStatus resource={users} /><ResourceStatus resource={projects} />
    <div className="stats">
      {users.data && <><Card className="stat">Всего пользователей<strong>{users.data.length}</strong></Card>
        <Card className="stat">Активных пользователей<strong>{users.data.filter(user => user.active).length}</strong></Card></>}
      {projects.data && <><Card className="stat">Всего проектов<strong>{projects.data.length}</strong></Card>
        <Card className="stat">Активных проектов<strong>{projects.data.filter(project => project.status === 'ACTIVE').length}</strong></Card></>}
    </div>
    <Card title="Быстрые действия"><ul className="record-list">
      <li><Link to="users">Пользователи →</Link><p className="muted">Управление учётными записями</p></li>
      <li><Link to="projects">Проекты →</Link><p className="muted">Создание, архивирование и назначение менеджеров</p></li>
    </ul></Card>
    {users.data && projects.data && <Card title="Сводка системы"><dl className="facts">
      <div><dt>Заблокированные пользователи</dt><dd>{users.data.filter(user => user.locked).length}</dd></div>
      <div><dt>Неактивные пользователи</dt><dd>{users.data.filter(user => !user.active).length}</dd></div>
      <div><dt>Архивные проекты</dt><dd>{projects.data.filter(project => project.status === 'ARCHIVED').length}</dd></div>
    </dl></Card>}
  </>
}

export function AdminUsers() {
  const user = useSessionUser()
  const users = useResource('admin-users', adminUsers)
  const [adding, setAdding] = useState(false)
  const [editing, setEditing] = useState('')
  const [editName, setEditName] = useState('')
  const [query, setQuery] = useState('')
  const [role, setRole] = useState('')
  const [status, setStatus] = useState('')
  const action = useAction(users.reload)
  const rows = users.data?.filter(item => (!role || role === item.role)
    && (!status || status === (item.locked ? 'LOCKED' : item.active ? 'ACTIVE' : 'INACTIVE'))
    && `${item.fullName} ${item.email} ${item.id}`.toLocaleLowerCase().includes(query.trim().toLocaleLowerCase()))
  function userForm(item?: AdminUser) {
    return <Form label={item ? 'Сохранить пользователя' : 'Создать пользователя'} onSave={data => {
      const fullName = item ? editName : data.get('fullName')
      if (!item || fullName !== item.fullName) {
        const nameError = validateFullName(fullName)
        if (nameError) throw new Error(nameError)
      }
      const values = { fullName, email: field(data, 'email') }
      if (item) return mutate(`/api/users/${item.id}`, 'PUT', values)
      const initialPassword = String(data.get('initialPassword'))
      if (new TextEncoder().encode(initialPassword).length > 72) throw new Error('Пароль должен занимать не более 72 байт UTF-8.')
      return mutate('/api/users', 'POST', { ...values, initialPassword, role: field(data, 'role') as SystemRole })
    }} after={() => { setEditing(''); setAdding(false); users.reload() }}>
      <label>ФИО<input name="fullName" required={!item} value={item ? editName : undefined}
        onChange={item ? event => setEditName(event.target.value) : undefined} onPaste={rejectMultilineNamePaste} /></label>
      <label>Email<input name="email" type="email" required maxLength={150} defaultValue={item?.email} /></label>
      {!item && <>
        <label>Начальный пароль<input type="password" autoComplete="new-password" name="initialPassword" minLength={8} required /></label>
        <label>Системная роль<select name="role"><Options values={systemRoles} /></select></label>
      </>}
    </Form>
  }

  return <>
    <PageHeading title="Управление пользователями" description="Учётные записи системы">
      <button className="button solid" onClick={() => setAdding(!adding)}>{adding ? 'Закрыть форму' : 'Создать пользователя'}</button>
    </PageHeading>
    {users.data && <div className="stats"><Card className="stat">Всего пользователей<strong>{users.data.length}</strong></Card>
      <Card className="stat">Активных<strong>{users.data.filter(item => item.active).length}</strong></Card>
      <Card className="stat">Заблокированных<strong>{users.data.filter(item => item.locked).length}</strong></Card></div>}
    {adding && <Card title="Новый пользователь">{userForm()}</Card>}
    <div className="filters panel">
      <label>Поиск<input type="search" maxLength={MAX_SEARCH_LENGTH} placeholder="Имя, email или ID" value={query} onChange={event => setQuery(event.target.value)} /></label>
      <label>Системная роль<select value={role} onChange={event => setRole(event.target.value)}><option value="">Все роли</option><Options values={systemRoles} /></select></label>
      <label>Состояние<select value={status} onChange={event => setStatus(event.target.value)}>
        <option value="">Все</option><option value="ACTIVE">Активные</option><option value="INACTIVE">Неактивные</option><option value="LOCKED">Заблокированные</option>
      </select></label>
    </div>
    <ResourceStatus resource={users} />
    {action.error && <p className="error-message" role="alert">{action.error}</p>}
    {rows && <Card title="Учётные записи">{rows.length ? <div className="table-scroll"><table>
      <thead><tr><th>Пользователь</th><th>Email</th><th>Роль</th><th>Регистрация</th><th>Статус</th><th>Действия</th></tr></thead>
      <tbody>{rows.map(item => <tr key={item.id}>
        <td><strong>{item.fullName}</strong><br /><code>{item.id}</code></td><td>{item.email}</td><td><Badge value={item.role} /></td>
        <td>{date(item.createdAt)}</td><td><Badge value={item.active ? 'ACTIVE' : 'INACTIVE'} />
          {item.locked && <Badge value="LOCKED" />}</td>
        <td><div className="actions">
          <button className="button" onClick={() => {
            setEditing(editing === item.id ? '' : item.id)
            setEditName(item.fullName)
          }}>Редактировать</button>
          {item.id !== user.id && <>
            <button className="button" disabled={action.pending} onClick={() => void action.run(
              () => mutate(`/api/users/${item.id}/active`, 'PATCH', { active: !item.active }))}>
              {item.active ? 'Деактивировать' : 'Активировать'}
            </button>
            <button className="button" disabled={action.pending} onClick={() => void action.run(
              () => mutate(`/api/users/${item.id}/locked`, 'PATCH', { locked: !item.locked }))}>
              {item.locked ? 'Разблокировать' : 'Заблокировать'}
            </button>
          </>}
        </div>{editing === item.id && userForm(item)}</td>
      </tr>)}</tbody>
    </table></div> : <p className="muted">Учётные записи не найдены.</p>}</Card>}
  </>
}

export function AdminProjects() {
  const projects = useResource('admin-projects', adminProjects)
  const users = useResource('admin-users', adminUsers)
  const mine = useResource('my-projects', () => get<Project[]>('/api/projects'))
  const [adding, setAdding] = useState(false)
  const [appointing, setAppointing] = useState('')
  const [query, setQuery] = useState('')
  const [status, setStatus] = useState('')
  const action = useAction(projects.reload)
  const rows = projects.data?.filter(project => (!status || project.status === status)
    && project.name.toLocaleLowerCase().includes(query.trim().toLocaleLowerCase()))
  const available = users.data?.filter(user => user.active && !user.locked) ?? []

  return <>
    <PageHeading title="Управление проектами" description="Проекты всей системы">
      <button className="button solid" onClick={() => setAdding(!adding)}>{adding ? 'Закрыть форму' : 'Создать проект'}</button>
    </PageHeading>
    {projects.data && <div className="stats"><Card className="stat">Всего проектов<strong>{projects.data.length}</strong></Card>
      <Card className="stat">Активных<strong>{projects.data.filter(project => project.status === 'ACTIVE').length}</strong></Card>
      <Card className="stat">Архивированных<strong>{projects.data.filter(project => project.status === 'ARCHIVED').length}</strong></Card></div>}
    {adding && <Card title="Новый проект"><ProjectForm onSave={data => mutate('/api/projects', 'POST', data)}
      after={() => { setAdding(false); projects.reload() }} /></Card>}
    <div className="filters panel">
      <label>Поиск<input type="search" maxLength={MAX_SEARCH_LENGTH} placeholder="Название проекта" value={query} onChange={event => setQuery(event.target.value)} /></label>
      <label>Статус<select value={status} onChange={event => setStatus(event.target.value)}>
        <option value="">Все статусы</option><option value="ACTIVE">Активные</option><option value="ARCHIVED">Архивные</option>
      </select></label>
    </div>
    <ResourceStatus resource={projects} />
    {action.error && <p className="error-message" role="alert">{action.error}</p>}
    {rows && <Card title="Все проекты системы">{rows.length === 0 ? <p className="muted">Проекты не найдены.</p> : <div className="table-scroll"><table>
      <thead><tr><th>Проект</th><th>Статус</th><th>Создан</th><th>Действия</th></tr></thead>
      <tbody>{rows.map(project => <tr key={project.id}>
        <td><strong>{project.name}</strong><p className="muted preserve">{project.description}</p></td>
        <td><Badge value={project.status} /></td><td>{date(project.createdAt)}</td>
        <td><div className="actions">
          {mine.data?.some(item => item.id === project.id) && <Link className="button" to={`/projects/${project.id}`}>Открыть проект</Link>}
          {project.status === 'ACTIVE' && <>
            <button className="button" onClick={() => setAppointing(appointing === project.id ? '' : project.id)}>Назначить менеджера</button>
            <button className="button danger" disabled={action.pending} onClick={() => {
              if (window.confirm(`Архивировать проект «${project.name}»?`)) void action.run(() => mutate(`/api/projects/${project.id}/archive`, 'POST'))
            }}>Архивировать</button>
          </>}
        </div>
        {appointing === project.id && project.status === 'ACTIVE' && <>
          <ResourceStatus resource={users} />
          {available.length > 0 && <Form label="Сохранить менеджера"
            onSave={data => mutate(`/api/projects/${project.id}/manager/${field(data, 'userId')}`, 'PUT')}
            after={() => { setAppointing(''); projects.reload(); mine.reload() }}>
            <label>Менеджер<select name="userId" required defaultValue=""><option value="">Выберите пользователя</option>
              {available.map(item => <option key={item.id} value={item.id}>{item.fullName} · {item.email}</option>)}
            </select></label>
          </Form>}
        </>}</td>
      </tr>)}</tbody>
    </table></div>}</Card>}
  </>
}
