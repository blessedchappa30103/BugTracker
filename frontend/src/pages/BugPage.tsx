import { useState } from 'react'
import { Link, useNavigate, useOutletContext, useParams } from 'react-router-dom'
import { get, mutate, request } from '../api/client'
import type { Assignment, Bug, Change, Membership, Release, Verification, VerificationResult } from '../api/types'
import type { ProjectContext } from '../components/Workspace'
import { Badge, Card, date, field, Form, History, instant, LimitedTextarea, localDate, PageHeading, ResourceStatus, shortId, useAction, useResource } from '../components/WorkspaceUI'
import { AssignmentForm, BugForm } from './BugsPage'
import { BugDiscussion, BugReferences, VerificationHistory } from './BugContent'

export function BugPage() {
  const info = useOutletContext<ProjectContext>()
  const { bugId = '' } = useParams()
  return <BugDetails key={bugId} bugId={bugId} info={info} />
}

function BugDetails({ bugId, info }: { bugId: string; info: ProjectContext }) {
  const { project, membership, editable, manager } = info
  const path = `/api/bugs/${bugId}`
  const base = `/projects/${project.id}`
  const navigate = useNavigate()
  const [editing, setEditing] = useState(false)
  const resource = useResource(path, async () => {
    const bug = await get<Bug>(path)
    if (bug.projectId !== project.id) throw new Error('Баг относится к другому проекту.')
    const [assignment, verifications] = await Promise.all([
      request<Assignment>(path + '/assignments/current'), get<Verification[]>(path + '/verifications'),
    ])
    return { bug, assignment, verifications }
  })
  const projectPath = `/api/projects/${project.id}`
  const members = useResource(`${projectPath}/members:${manager}`, () => manager
    ? get<Membership[]>(projectPath + '/members') : Promise.resolve([]))
  const releases = useResource(projectPath + '/releases', () => get<Release[]>(projectPath + '/releases'))
  const history = useResource(`${path}/history:${Boolean(resource.data)}`, () => resource.data
    ? get<Change[]>(path + '/history') : Promise.resolve([]))
  function reload() {
    resource.reload()
    history.reload()
  }
  const action = useAction(reload)
  if (resource.error || !resource.data) return <ResourceStatus resource={resource} />

  const { bug, assignment, verifications } = resource.data
  const tester = editable && membership.role === 'TESTER'
  const authorCanEdit = tester && bug.authorId === membership.userId && bug.status === 'OPEN'
  const executor = editable && membership.role === 'DEVELOPER' && assignment?.executorId === membership.userId
  const canVerify = tester && bug.status === 'ON_VERIFICATION' && !!assignment
  const plannedRelease = releases.data?.find(release => release.id === bug.plannedReleaseId)
  const planned = releases.data?.filter(release => release.status === 'PLANNED') ?? []
  const busy = action.pending || resource.loading

  return <>
    <PageHeading title={bug.title} description={`${shortId(bug.id)} · ${project.name}`}>
      <div className="actions"><Badge value={bug.status} /><Badge value={bug.priority} />
        {tester && bug.status === 'OPEN' && <button className="button solid" disabled={busy}
          onClick={() => void action.run(() => mutate(path + '/submit-for-fix', 'POST'))}>Передать на исправление</button>}
        {executor && bug.status === 'PLANNED' && <button className="button solid" disabled={busy}
          onClick={() => void action.run(() => mutate(path + '/start-work', 'POST'))}>Начать работу</button>}
        {executor && bug.status === 'IN_PROGRESS' && <button className="button solid" disabled={busy}
          onClick={() => void action.run(() => mutate(path + '/submit-for-verification', 'POST'))}>Передать на проверку</button>}
        {authorCanEdit && <button className="button" onClick={() => setEditing(!editing)}>{editing ? 'Закрыть форму' : 'Редактировать баг'}</button>}
        {(authorCanEdit || (manager && !assignment)) && <button className="button danger" disabled={busy} onClick={() => {
          if (window.confirm('Удалить баг?')) void action.run(() => mutate(path, 'DELETE'), () => navigate(base + '/bugs'))
        }}>Удалить баг</button>}
      </div>
    </PageHeading>
    <ResourceStatus resource={resource} />
    {action.error && <p className="error-message" role="alert">{action.error}</p>}
    {editing && authorCanEdit && <Card title="Редактирование бага"><BugForm bug={bug} onSave={data => mutate(path, 'PUT', data)}
      after={() => { setEditing(false); reload() }} /></Card>}
    <div className="detail-columns">
      <div className="stack">
        <Card title="Основная информация"><dl className="facts">
          <div><dt>ID бага</dt><dd><code>{bug.id}</code></dd></div>
          <div><dt>Проект</dt><dd>{project.name}</dd></div>
          <div><dt>Автор</dt><dd>{bug.authorFullName}</dd></div>
          <div><dt>Исполнитель</dt><dd>{assignment?.executorFullName ?? '—'}</dd></div>
          <div><dt>Создан</dt><dd>{date(bug.createdAt)}</dd></div>
          <div><dt>Дедлайн</dt><dd>{date(bug.deadline)}</dd></div>
        </dl></Card>
        <Card title="Описание проблемы"><p className="preserve">{bug.description}</p>
          <div className="divider" /><h3>Шаги воспроизведения</h3><p className="preserve">{bug.stepsToReproduce || '—'}</p>
        </Card>
        <Card><div className="project-grid">
          <div><h3>Ожидаемый результат</h3><p className="preserve muted">{bug.expectedResult || '—'}</p></div>
          <div><h3>Фактический результат</h3><p className="preserve muted">{bug.actualResult || '—'}</p></div>
        </div></Card>
        <BugDiscussion path={path} editable={editable} userId={membership.userId} reloadHistory={history.reload} />
        {canVerify && <Card title="Результат проверки"><Form after={reload} actions={<div className="verification-actions">
          <button type="submit" name="result" value="FIXED" className="button solid fixed">Исправлено</button>
          <button type="submit" name="result" value="NOT_FIXED" className="button solid not-fixed">Не исправлено</button>
        </div>} onSave={data => {
          const result = field(data, 'result') as VerificationResult
          if (result !== 'FIXED' && result !== 'NOT_FIXED') throw new Error('Выберите результат проверки.')
          return mutate(path + '/verifications', 'POST', { result, comment: field(data, 'comment') || null })
        }}>
          <LimitedTextarea label="Комментарий тестировщика" name="comment" maxLength={5000} />
        </Form></Card>}
        <VerificationHistory entries={verifications} />
      </div>
      <div className="stack">
        <BugReferences path={path} editable={executor && bug.status === 'IN_PROGRESS'} reloadHistory={history.reload} />
        <Card title="Контекст назначения"><dl className="facts">
          <div><dt>Исполнитель</dt><dd>{assignment?.executorFullName ?? 'Нет активного назначения'}</dd></div>
          {assignment && <>
            <div><dt>Назначил</dt><dd>{assignment.assignedByFullName}</dd></div>
            <div><dt>Дата назначения</dt><dd>{date(assignment.assignedAt)}</dd></div>
            <div><dt>Состояние</dt><dd><Badge value={assignment.status} /></dd></div>
          </>}
          <div><dt>Целевой релиз</dt><dd>{bug.plannedReleaseId ? <Link to={`${base}/releases/${bug.plannedReleaseId}`}>
            {plannedRelease ? `${plannedRelease.version} · ${plannedRelease.name}` : shortId(bug.plannedReleaseId)}
          </Link> : '—'}</dd></div>
        </dl>
        {manager && bug.status === 'PLANNED' && (assignment
          ? <button className="button danger" disabled={busy} onClick={() => void action.run(
            () => mutate(path + '/assignments/cancel', 'POST'))}>Отменить назначение</button>
          : <><ResourceStatus resource={members} />{members.data && <AssignmentForm bug={bug} members={members.data} after={reload} />}</>)}
        </Card>
        {manager && <Card title="Планирование">
          <Form label="Сохранить дедлайн" after={reload} onSave={data =>
            mutate(path + '/deadline', 'PATCH', { deadline: instant(field(data, 'deadline')) })}>
            <label>Срок исправления<input key={bug.deadline ?? ''} type="datetime-local" name="deadline" defaultValue={localDate(bug.deadline)} /></label>
          </Form>
          <ResourceStatus resource={releases} />
          {planned.length > 0 && <Form label="Назначить целевой релиз" after={reload} onSave={data =>
            mutate(`${path}/planned-release/${field(data, 'releaseId')}`, 'PUT')}>
            <label>Запланированный релиз<select key={bug.plannedReleaseId} name="releaseId" required
              defaultValue={planned.some(release => release.id === bug.plannedReleaseId) ? bug.plannedReleaseId! : ''}>
              <option value="">Выберите релиз</option>
              {planned.map(release => <option key={release.id} value={release.id}>{release.version} · {release.name}</option>)}
            </select></label>
          </Form>}
        </Card>}
        <Card title="История изменений"><ResourceStatus resource={history} />{history.data && <History changes={history.data} kind="bug" previewCount={3} />}</Card>
      </div>
    </div>
  </>
}
