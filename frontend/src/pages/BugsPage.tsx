import { useState } from 'react'
import { Link, Navigate, useNavigate, useOutletContext, useSearchParams } from 'react-router-dom'
import { get, mutate, request } from '../api/client'
import type { Assignment, Bug, BugData, BugPriority, Membership } from '../api/types'
import type { ProjectContext } from '../components/Workspace'
import {
  Badge, bugStatuses, Card, date, field, Form, LimitedTextarea, MAX_SEARCH_LENGTH, Options, PageHeading,
  priorities, ResourceStatus, shortId, useResource,
} from '../components/WorkspaceUI'

export function BugForm({ bug, onSave, after }: {
  bug?: Bug
  onSave: (data: BugData) => Promise<unknown>
  after?: () => void
}) {
  return <Form label={bug ? 'Сохранить баг' : 'Создать баг'} after={after} onSave={data => onSave({
    title: field(data, 'title'), description: field(data, 'description'),
    priority: field(data, 'priority') as BugPriority,
    stepsToReproduce: field(data, 'stepsToReproduce') || null,
    expectedResult: field(data, 'expectedResult') || null,
    actualResult: field(data, 'actualResult') || null,
    deadline: bug?.deadline ?? null,
  })}>
    <label>Название<input name="title" defaultValue={bug?.title} required maxLength={255} /></label>
    <LimitedTextarea label="Описание" name="description" defaultValue={bug?.description} maxLength={10000} required />
    <label>Приоритет<select name="priority" defaultValue={bug?.priority ?? 'MEDIUM'}><Options values={priorities} /></select></label>
    <LimitedTextarea label="Шаги воспроизведения" name="stepsToReproduce" defaultValue={bug?.stepsToReproduce} maxLength={10000} />
    <LimitedTextarea label="Ожидаемый результат" name="expectedResult" defaultValue={bug?.expectedResult} maxLength={5000} />
    <LimitedTextarea label="Фактический результат" name="actualResult" defaultValue={bug?.actualResult} maxLength={5000} />
  </Form>
}

export function BugsPage() {
  const { project, membership, editable } = useOutletContext<ProjectContext>()
  const [params, setParams] = useSearchParams()
  const [adding, setAdding] = useState(false)
  const navigate = useNavigate()
  const base = `/api/projects/${project.id}/bugs`
  const path = params.size ? `${base}?${params}` : base
  const bugs = useResource(path, () => get<Bug[]>(path))
  function filter(name: string, value: string) {
    const next = new URLSearchParams(params)
    if (value) next.set(name, value)
    else next.delete(name)
    setParams(next, { replace: true })
  }
  return <>
    <PageHeading title="Баги" description={project.name}>
      {editable && membership.role === 'TESTER' && <button className="button solid" onClick={() => setAdding(!adding)}>
        {adding ? 'Закрыть форму' : 'Создать баг'}
      </button>}
    </PageHeading>
    {adding && editable && membership.role === 'TESTER' && <Card title="Новый баг"><BugForm onSave={async data => {
      const bug = await mutate<Bug>(base, 'POST', data)
      if (bug) navigate(bug.id)
      else { setAdding(false); bugs.reload() }
    }} /></Card>}
    <div className="filters panel">
      <label>Статус<select value={params.get('status') ?? ''} onChange={event => filter('status', event.target.value)}>
        <option value="">Все статусы</option><Options values={bugStatuses} />
      </select></label>
      <label>Приоритет<select value={params.get('priority') ?? ''} onChange={event => filter('priority', event.target.value)}>
        <option value="">Все приоритеты</option><Options values={priorities} />
      </select></label>
      <label className="filter-search">Поиск<input type="search" maxLength={MAX_SEARCH_LENGTH} value={params.get('query') ?? ''} placeholder="Название или описание"
        onChange={event => filter('query', event.target.value)} /></label>
      <label className="check"><input type="checkbox" checked={params.get('assignedToMe') === 'true'}
        onChange={event => filter('assignedToMe', event.target.checked ? 'true' : '')} /> Назначены мне</label>
    </div>
    <ResourceStatus resource={bugs} />
    {bugs.data && <Card title={`Баги · ${bugs.data.length}`}>{bugs.data.length === 0 ? <p className="muted">Баги не найдены.</p> : <div className="table-scroll"><table>
      <thead><tr><th>ID</th><th>Название</th><th>Приоритет</th><th>Статус</th><th>Создан</th><th>Дедлайн</th></tr></thead>
      <tbody>{bugs.data.map(bug => <tr key={bug.id}>
        <td><Link to={bug.id} title={bug.id}>{shortId(bug.id)}</Link></td><td><Link to={bug.id}>{bug.title}</Link></td>
        <td><Badge value={bug.priority} /></td><td><Badge value={bug.status} /></td>
        <td>{date(bug.createdAt)}</td><td>{date(bug.deadline)}</td>
      </tr>)}</tbody>
    </table></div>}</Card>}
  </>
}

export function AssignmentForm({ bug, members, after, showCandidates = false }: {
  bug: Bug; members: Membership[]; after: () => void; showCandidates?: boolean
}) {
  const candidates = members.filter(member => member.status === 'ACTIVE' && member.role === 'DEVELOPER'
    && member.userId !== bug.authorId)
  if (!candidates.length) return <p className="muted">Нет подходящих разработчиков с активным членством.</p>
  return <Form label="Назначить исполнителя" after={after} onSave={data =>
    mutate(`/api/bugs/${bug.id}/assignments`, 'POST', { executorId: field(data, 'executorId') })}>
    {showCandidates ? <div className="candidate-list">
      <h3>Доступные разработчики</h3>
      {candidates.map(member => <label className="check candidate" key={member.id}>
        <input type="radio" name="executorId" value={member.userId} required />
        <span className="avatar" aria-hidden="true">{member.userFullName.slice(0, 1)}</span>
        <span>{member.userFullName}</span>
      </label>)}
    </div> : <label>Разработчик<select name="executorId" defaultValue="" required><option value="">Выберите разработчика</option>
      {candidates.map(member => <option key={member.id} value={member.userId}>{member.userFullName}</option>)}
    </select></label>}
  </Form>
}

export function AssignmentsPage() {
  const { project, manager } = useOutletContext<ProjectContext>()
  const [selected, setSelected] = useState('')
  const [confirmed, setConfirmed] = useState(false)
  const [priority, setPriority] = useState('')
  const [query, setQuery] = useState('')
  const base = `/api/projects/${project.id}`
  const members = useResource(`${base}/members:${manager}`, () => manager ? get<Membership[]>(base + '/members') : Promise.resolve([]))
  const params = new URLSearchParams({ status: 'PLANNED' })
  if (priority) params.set('priority', priority)
  if (query.trim()) params.set('query', query.trim())
  const list = useResource(`${base}/bugs?${params}:${manager}`, async () => {
    if (!manager) return []
    const bugs = await get<Bug[]>(`${base}/bugs?${params}`)
    // The backend exposes assignments per bug. Limit concurrent reads.
    const rows: { bug: Bug; assignment?: Assignment }[] = []
    for (let start = 0; start < bugs.length; start += 8) {
      const batch = await Promise.all(bugs.slice(start, start + 8).map(async bug => ({
        bug, assignment: await request<Assignment>(`/api/bugs/${bug.id}/assignments/current`),
      })))
      rows.push(...batch)
    }
    return rows
  })
  if (!manager) return <Navigate to={`/projects/${project.id}/bugs`} replace />
  const row = list.data?.find(item => item.bug.id === selected) ?? list.data?.[0]
  return <>
    <PageHeading title="Назначения" description={`Запланированные баги проекта ${project.name}`} />
    {confirmed && <p className="assignment-confirmation" role="status">
      <img src="/design/assignment-confirmed.svg" alt="" /> Назначение выполнено
    </p>}
    <div className="filters panel">
      <label>Приоритет<select value={priority} onChange={event => setPriority(event.target.value)}>
        <option value="">Все приоритеты</option><Options values={priorities} /></select></label>
      <label className="filter-search">Поиск<input type="search" maxLength={MAX_SEARCH_LENGTH} value={query} onChange={event => setQuery(event.target.value)} /></label>
    </div>
    <ResourceStatus resource={list} />
    <div className="detail-columns">
      <Card title="Запланированные баги">{list.data?.length === 0 && <p className="muted">Нет запланированных багов.</p>}
        <ul className="record-list">{list.data?.map(item => <li key={item.bug.id}>
          <button type="button" aria-pressed={row?.bug.id === item.bug.id} className="row-button" onClick={() => { setSelected(item.bug.id); setConfirmed(false) }}>
            <span className="muted">{shortId(item.bug.id)}</span><strong>{item.bug.title}</strong>
            <span>{item.assignment?.executorFullName ?? 'Ожидает назначения'}</span>
          </button>
        </li>)}</ul>
      </Card>
      {row && <Card title={row.bug.title}><p className="preserve">{row.bug.description}</p>
        <p><Link to={`../bugs/${row.bug.id}`}>Открыть карточку бага →</Link></p>
        <ResourceStatus resource={members} />
        {row.assignment ? <p>Исполнитель: <strong>{row.assignment.executorFullName}</strong></p>
          : members.data && <AssignmentForm key={row.bug.id} bug={row.bug} members={members.data} showCandidates after={() => { setConfirmed(true); list.reload() }} />}
      </Card>}
    </div>
  </>
}
