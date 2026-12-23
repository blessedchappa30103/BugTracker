import { useState } from 'react'
import { Link } from 'react-router-dom'
import { get } from '../api/client'
import type { Project } from '../api/types'
import { Badge, Card, date, MAX_SEARCH_LENGTH, PageHeading, ResourceStatus, useResource } from '../components/WorkspaceUI'

export function ProjectListPage() {
  const projects = useResource('my-projects', () => get<Project[]>('/api/projects'))
  const [query, setQuery] = useState('')
  const [status, setStatus] = useState('')
  const list = projects.data?.filter(project => project.name.toLocaleLowerCase().includes(query.trim().toLocaleLowerCase())
    && (!status || project.status === status))
  return <>
    <PageHeading title="Проекты" description="Рабочие пространства, в которых вы участвуете" />
    <div className="filters panel">
      <label>Поиск<input type="search" maxLength={MAX_SEARCH_LENGTH} value={query} onChange={event => setQuery(event.target.value)} placeholder="Название проекта" /></label>
      <label>Статус<select value={status} onChange={event => setStatus(event.target.value)}>
        <option value="">Все статусы</option><option value="ACTIVE">Активные</option><option value="ARCHIVED">Архивные</option>
      </select></label>
    </div>
    <ResourceStatus resource={projects} />
    {list?.length === 0 && <Card>Нет доступных проектов по выбранным условиям.</Card>}
    <div className="project-grid">{list?.map(project => <Card key={project.id}>
      <div className="card-heading"><h2>{project.name}</h2><Badge value={project.status} /></div>
      <p className="muted preserve">{project.description}</p>
      <dl className="facts"><div><dt>Создан</dt><dd>{date(project.createdAt)}</dd></div></dl>
      <Link className="button solid" to={`/projects/${project.id}`}>Открыть проект</Link>
    </Card>)}</div>
  </>
}
