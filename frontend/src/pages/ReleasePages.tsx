import { useState } from 'react'
import { Link, useNavigate, useOutletContext, useParams } from 'react-router-dom'
import { get, mutate } from '../api/client'
import type { Bug, Change, Release, ReleaseData, ReleaseDetails as ReleaseDetailsData } from '../api/types'
import type { ProjectContext } from '../components/Workspace'
import {
  Badge, Card, date, field, Form, History, instant, LimitedTextarea, localDate, MAX_SEARCH_LENGTH, Options, PageHeading,
  releaseStatuses, ResourceStatus, shortId, useAction, useResource,
} from '../components/WorkspaceUI'

function ReleaseForm({ release, onSave, after }: {
  release?: Release
  onSave: (data: ReleaseData) => Promise<unknown>
  after?: () => void
}) {
  return <Form label={release ? 'Сохранить релиз' : 'Создать релиз'} after={after} onSave={data => onSave({
    name: field(data, 'name'), version: field(data, 'version'), description: field(data, 'description'),
    plannedDate: instant(field(data, 'plannedDate')),
  })}>
    <label>Версия<input name="version" defaultValue={release?.version} maxLength={255} required /></label>
    <label>Название<input name="name" defaultValue={release?.name} maxLength={255} required /></label>
    <LimitedTextarea label="Описание" name="description" defaultValue={release?.description} maxLength={5000} required />
    <label>Планируемая дата<input type="datetime-local" name="plannedDate" defaultValue={localDate(release?.plannedDate ?? null)} /></label>
  </Form>
}

export function ReleasesPage() {
  const { project, manager } = useOutletContext<ProjectContext>()
  const [adding, setAdding] = useState(false)
  const [query, setQuery] = useState('')
  const [status, setStatus] = useState('')
  const [order, setOrder] = useState('upcoming')
  const navigate = useNavigate()
  const path = `/api/projects/${project.id}/releases`
  const resource = useResource(path, () => get<Release[]>(path))
  const releases = resource.data?.filter(release => (!status || status === release.status)
    && `${release.name} ${release.version}`.toLocaleLowerCase().includes(query.trim().toLocaleLowerCase()))
    .sort((a, b) => {
      const left = a.plannedDate ? Date.parse(a.plannedDate) : Infinity
      const right = b.plannedDate ? Date.parse(b.plannedDate) : Infinity
      if (left === right) return a.version.localeCompare(b.version, 'ru', { numeric: true })
      if (!a.plannedDate || !b.plannedDate) return left < right ? -1 : 1
      return order === 'upcoming' ? left - right : right - left
    })
  return <>
    <PageHeading title="Релизы" description={project.name}>
      {manager && <button className="button solid" onClick={() => setAdding(!adding)}>{adding ? 'Закрыть форму' : 'Создать релиз'}</button>}
    </PageHeading>
    {resource.data && <div className="stats">
      <Card className="stat">Всего релизов<strong>{resource.data.length}</strong></Card>
      <Card className="stat">Запланировано<strong>{resource.data.filter(item => item.status === 'PLANNED').length}</strong></Card>
      <Card className="stat">Опубликовано<strong>{resource.data.filter(item => item.status === 'PUBLISHED').length}</strong></Card>
    </div>}
    {manager && adding && <Card title="Запланировать релиз"><ReleaseForm onSave={async data => {
      const created = await mutate<Release>(path, 'POST', data)
      if (created) navigate(created.id)
      else { setAdding(false); resource.reload() }
    }} /></Card>}
    <div className="filters panel">
      <label>Статус<select value={status} onChange={event => setStatus(event.target.value)}><option value="">Все статусы</option>
        <Options values={releaseStatuses} />
      </select></label>
      <label className="filter-search">Поиск<input type="search" maxLength={MAX_SEARCH_LENGTH} placeholder="Название или версия" value={query}
        onChange={event => setQuery(event.target.value)} /></label>
      <label>Сортировка<select value={order} onChange={event => setOrder(event.target.value)}>
        <option value="upcoming">Сначала ранние даты</option><option value="latest">Сначала поздние даты</option>
      </select></label>
    </div>
    <ResourceStatus resource={resource} />
    {releases && <Card title="Релизы проекта">{releases.length === 0 ? <p className="muted">Релизы не найдены.</p> : <div className="table-scroll"><table>
      <thead><tr><th>Версия</th><th>Название</th><th>Статус</th><th>Планируемая дата</th><th>Дата публикации</th></tr></thead>
      <tbody>{releases.map(release => <tr key={release.id}>
        <td><Link to={release.id}>{release.version}</Link></td><td><Link to={release.id}>{release.name}</Link></td>
        <td><Badge value={release.status} /></td><td>{date(release.plannedDate)}</td><td>{date(release.releasedAt)}</td>
      </tr>)}</tbody>
    </table></div>}</Card>}
  </>
}

export function ReleasePage() {
  const info = useOutletContext<ProjectContext>()
  const { releaseId = '' } = useParams()
  return <ReleaseDetails key={releaseId} id={releaseId} info={info} />
}

function ReleaseDetails({ id, info }: { id: string; info: ProjectContext }) {
  const { project, manager } = info
  const path = `/api/releases/${id}`
  const [editing, setEditing] = useState(false)
  const [query, setQuery] = useState('')
  const resource = useResource(path, async () => {
    const details = await get<ReleaseDetailsData>(path)
    if (details.release.projectId !== project.id) throw new Error('Релиз относится к другому проекту.')
    return details
  })
  const history = useResource(`${path}/history:${Boolean(resource.data)}`, () => resource.data
    ? get<Change[]>(path + '/history') : Promise.resolve([]))
  const bugs = useResource(`release-closed-bugs:${project.id}`, () => get<Bug[]>(`/api/projects/${project.id}/bugs?status=CLOSED`))
  function reload() {
    resource.reload()
    history.reload()
    bugs.reload()
  }
  const action = useAction(reload)
  if (resource.error || !resource.data) return <ResourceStatus resource={resource} />
  const { release, links } = resource.data
  const canEdit = manager && release.status === 'PLANNED'
  const unavailableIds = new Set(links.map(link => link.bugId))
  const cancelledIds = new Set<string>()
  // Cancelled links disappear from the response. History identifies the existing pair.
  for (const change of history.data ?? []) {
    const match = /^bug\.([0-9a-f-]{36})\.status$/i.exec(change.fieldName)
    if (match) {
      unavailableIds.add(match[1])
      if (change.newValue === 'CANCELLED') cancelledIds.add(match[1])
    }
  }
  const candidates = bugs.data?.filter(bug => !unavailableIds.has(bug.id)
    && `${bug.title} ${bug.id}`.toLocaleLowerCase().includes(query.trim().toLocaleLowerCase()))
  const busy = action.pending || resource.loading

  return <>
    <PageHeading title={`${release.version} — ${release.name}`} description={project.name}>
      <div className="actions"><Badge value={release.status} />
        {canEdit && <>
          <button className="button" onClick={() => setEditing(!editing)}>{editing ? 'Закрыть форму' : 'Редактировать релиз'}</button>
          <button className="button solid" disabled={busy} onClick={() => {
            if (window.confirm('Опубликовать релиз?')) void action.run(() => mutate(path + '/publish', 'POST'))
          }}>Опубликовать</button>
          <button className="button danger" disabled={busy} onClick={() => {
            if (window.confirm('Отменить релиз?')) void action.run(() => mutate(path + '/cancel', 'POST'))
          }}>Отменить релиз</button>
        </>}
      </div>
    </PageHeading>
    <ResourceStatus resource={resource} />
    {action.error && <p className="error-message" role="alert">{action.error}</p>}
    {editing && canEdit && <Card title="Редактирование релиза"><ReleaseForm release={release}
      onSave={data => mutate(path, 'PUT', data)} after={() => { setEditing(false); reload() }} /></Card>}
    <div className="release-columns">
      <Card title="Информация о релизе">
        <p className="preserve">{release.description}</p>
        <dl className="facts"><div><dt>Планируемая дата</dt><dd>{date(release.plannedDate)}</dd></div>
          <div><dt>Дата публикации</dt><dd>{date(release.releasedAt)}</dd></div>
          <div><dt>Включено багов</dt><dd>{links.length}</dd></div>
        </dl>
      </Card>
      <Card title="Состав релиза">
        <ResourceStatus resource={bugs} />
        {canEdit && candidates && <>
          <label className="input-label">Поиск багов<input type="search" maxLength={MAX_SEARCH_LENGTH} value={query} onChange={event => setQuery(event.target.value)}
            placeholder="Название или ID" /></label>
          {candidates.length ? <Form label="Добавить баг" after={() => { setQuery(''); reload() }}
            onSave={data => mutate(`${path}/bugs/${field(data, 'bugId')}`, 'POST')}>
            <label>Закрытый баг<select key={query} name="bugId" required defaultValue=""><option value="">Выберите баг</option>
              {candidates.map(bug => <option key={bug.id} value={bug.id}>{bug.title} · {shortId(bug.id)}</option>)}
            </select></label>
          </Form> : <p className="muted">Подходящие закрытые баги не найдены.</p>}
        </>}
        {links.length === 0 ? <p className="muted">В состав не включены баги.</p> : <ul className="record-list composition">
          {links.map(link => {
            const bug = bugs.data?.find(item => item.id === link.bugId)
            return <li key={link.id}>
              <div className="card-heading"><Link to={`/projects/${project.id}/bugs/${link.bugId}`} title={link.bugId}>
                {bug?.title ?? shortId(link.bugId)}
              </Link><Badge value={link.status} /></div>
              <small className="muted">{date(link.createdAt)}</small>
              {link.releasesNotes && <p className="preserve">{link.releasesNotes}</p>}
              {canEdit && link.status === 'PLANNED' && <button className="button danger" disabled={busy}
                onClick={() => {
                  if (window.confirm('Исключить баг? Повторно включить его в этот релиз нельзя.')) {
                    void action.run(() => mutate(`${path}/bugs/${link.bugId}/cancel`, 'POST'))
                  }
                }}>Исключить из релиза</button>}
            </li>
          })}
        </ul>}
        {cancelledIds.size > 0 && <details><summary>Исключённые баги</summary><ul className="record-list">
          {[...cancelledIds].map(bugId => <li key={bugId}>
            <Link to={`/projects/${project.id}/bugs/${bugId}`}>{bugs.data?.find(bug => bug.id === bugId)?.title ?? shortId(bugId)}</Link>
            {' '}<Badge value="CANCELLED" />
          </li>)}
        </ul></details>}
      </Card>
    </div>
    <Card title="История релиза"><ResourceStatus resource={history} />{history.data && <History changes={history.data} kind="release" />}</Card>
  </>
}
