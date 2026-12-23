import { useCallback, useEffect, useId, useRef, useState } from 'react'
import type { FormEvent, ReactNode } from 'react'
import type { Change } from '../api/types'

export function errorMessage(error: unknown) {
  return error instanceof Error ? error.message : 'Не удалось выполнить операцию.'
}

export function useResource<T>(key: string, load: () => Promise<T>, refreshKey?: string) {
  const [attempt, setAttempt] = useState(0)
  const [result, setResult] = useState<{ key: string; attempt: number; data?: T; error?: Error }>()
  useEffect(() => {
    let active = true
    void load().then(
      data => { if (active) setResult({ key, attempt, data }) },
      error => { if (active) setResult({ key, attempt, error: error instanceof Error ? error : new Error(errorMessage(error)) }) },
    )
    return () => { active = false }
    // The key describes the request; inline loaders can change identity on every render.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [key, attempt, refreshKey])
  const reload = useCallback(() => setAttempt(previous => previous + 1), [])
  const current = result?.key === key ? result : undefined
  return {
    data: current?.data,
    error: current?.attempt === attempt ? current.error : undefined,
    loading: current?.attempt !== attempt,
    reload,
  }
}

export function ResourceStatus({ resource, loading = 'Загрузка…' }: {
  resource: { error?: Error; loading: boolean; reload: () => void }; loading?: string
}) {
  if (resource.error) return <div className="notice error-message" role="alert">
    {resource.error.message} <button className="button" onClick={resource.reload}>Повторить</button>
  </div>
  return resource.loading ? <p className="notice" role="status">{loading}</p> : null
}

export function useAction(after?: () => void) {
  const lock = useRef(false)
  const [pending, setPending] = useState(false)
  const [error, setError] = useState('')
  async function run(task: () => Promise<unknown>, success?: () => void) {
    if (lock.current) return
    lock.current = true
    setPending(true)
    setError('')
    try {
      await task()
      after?.()
      success?.()
    } catch (cause) {
      setError(errorMessage(cause))
    } finally {
      lock.current = false
      setPending(false)
    }
  }
  return { pending, error, run }
}

export function Form({ children, onSave, label = 'Сохранить', after, className, actions }: {
  children: ReactNode
  onSave: (data: FormData) => Promise<unknown>
  label?: string
  after?: () => void
  className?: string
  actions?: ReactNode
}) {
  const action = useAction()
  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = event.currentTarget
    const data = new FormData(form, (event.nativeEvent as SubmitEvent).submitter)
    void action.run(() => onSave(data), () => { form.reset(); after?.() })
  }
  return <form onSubmit={submit} className={className} aria-busy={action.pending}>
    <fieldset disabled={action.pending}>
      {children}
      {action.error && <p className="error-message" role="alert">{action.error}</p>}
      {actions ?? <button type="submit" className="button solid">{action.pending ? 'Сохраняем…' : label}</button>}
      {actions && action.pending && <p role="status">Сохраняем…</p>}
    </fieldset>
  </form>
}

export const MAX_SEARCH_LENGTH = 255

export function LimitedTextarea({ label, maxLength, defaultValue, ...props }: {
  label: string
  name: string
  maxLength: number
  defaultValue?: string | null
  required?: boolean
  placeholder?: string
}) {
  const id = useId()
  const input = useRef<HTMLTextAreaElement>(null)
  const [length, setLength] = useState(defaultValue?.length ?? 0)
  const [pasteRejected, setPasteRejected] = useState(false)
  const tooLong = length > maxLength
  const limitMessage = `Сократите текст до ${maxLength} символов.`

  useEffect(() => {
    input.current?.setCustomValidity(tooLong ? limitMessage : '')
  }, [tooLong, limitMessage])

  useEffect(() => {
    const textarea = input.current
    const form = textarea?.form
    if (!textarea || !form) return
    setLength(textarea.value.length)
    const reset = () => {
      setLength(textarea.defaultValue.length)
      setPasteRejected(false)
    }
    form.addEventListener('reset', reset)
    return () => form.removeEventListener('reset', reset)
  }, [])

  return <div className="text-field">
    <label htmlFor={id}>{label}</label>
    <textarea {...props} id={id} ref={input} defaultValue={defaultValue ?? ''} maxLength={maxLength}
      aria-invalid={tooLong} aria-describedby={`${id}-length`}
      onChange={event => {
        setLength(event.currentTarget.value.length)
        setPasteRejected(false)
      }}
      onPaste={event => {
        const { value, selectionStart, selectionEnd } = event.currentTarget
        const pasted = event.clipboardData.getData('text').replace(/\r\n?/g, '\n')
        if (value.length - (selectionEnd - selectionStart) + pasted.length > maxLength) {
          event.preventDefault()
          setPasteRejected(true)
        }
      }} />
    <small id={`${id}-length`} className={tooLong || pasteRejected ? 'error-message' : 'muted'}>
      {length} / {maxLength}
      {tooLong && ` · ${limitMessage}`}
      {pasteRejected && ` · Вставка отменена. Максимум ${maxLength} символов.`}
    </small>
  </div>
}

export function PageHeading({ title, description, children }: { title: string; description?: string; children?: ReactNode }) {
  return <header className="page-heading"><div><h1>{title}</h1>{description && <p>{description}</p>}</div>{children}</header>
}

export function Card({ title, children, className = '' }: { title?: string; children: ReactNode; className?: string }) {
  return <section className={`panel ${className}`}>{title && <h2>{title}</h2>}{children}</section>
}

export const bugStatuses = { OPEN: 'Открыт', PLANNED: 'Запланирован', IN_PROGRESS: 'В работе', ON_VERIFICATION: 'На проверке', CLOSED: 'Закрыт' }
export const priorities = { LOW: 'Низкий', MEDIUM: 'Средний', HIGH: 'Высокий', CRITICAL: 'Критический' }
export const projectRoles = { MANAGER: 'Менеджер', DEVELOPER: 'Разработчик', TESTER: 'Тестировщик' }
export const releaseStatuses = { PLANNED: 'Запланирован', IN_DEVELOPMENT: 'В разработке', PUBLISHED: 'Опубликован', CANCELLED: 'Отменён' }
const labels: Record<string, string> = {
  ...bugStatuses, ...priorities, ...projectRoles, ...releaseStatuses,
  ACTIVE: 'Активен', ARCHIVED: 'Архивирован', INACTIVE: 'Неактивен', LOCKED: 'Заблокирован',
  RELEASED: 'Выпущено', COMPLETED: 'Завершено', FIXED: 'Исправлено', NOT_FIXED: 'Не исправлено',
}

export function Badge({ value }: { value: string }) {
  return <span className={`badge badge-${value.toLowerCase()}`}>{labels[value] ?? value}</span>
}
export function Options({ values }: { values: Record<string, string> }) {
  return <>{Object.entries(values).map(([value, label]) => <option key={value} value={value}>{label}</option>)}</>
}
export const date = (value: string | null | undefined) => value
  ? new Date(value).toLocaleString('ru-RU', { dateStyle: 'medium', timeStyle: 'short' }) : '—'
export const shortId = (id: string) => id.slice(0, 8)
export const field = (data: FormData, name: string) => String(data.get(name) ?? '').trim()
export const instant = (value: string) => value ? new Date(value).toISOString() : null
export function localDate(value: string | null) {
  if (!value) return ''
  const timestamp = new Date(value)
  return new Date(timestamp.getTime() - timestamp.getTimezoneOffset() * 60000).toISOString().slice(0, 16)
}

export function ExternalLink({ url }: { url: string }) {
  let safe = false
  try { safe = ['http:', 'https:'].includes(new URL(url).protocol) } catch { /* Show malformed values as text. */ }
  return safe ? <a href={url} target="_blank" rel="noopener noreferrer">{url}</a> : <span>{url}</span>
}

function historyMarker(change: Change) {
  if (change.newValue === 'ON_VERIFICATION') return 'purple'
  if (change.fieldName === 'deadline' || change.newValue === 'IN_PROGRESS') return 'orange'
  return 'blue'
}

const historyFieldLabels: Record<string, string> = {
  status: 'Статус', assignmentStatus: 'Статус назначения', title: 'Название', name: 'Название',
  description: 'Описание', priority: 'Приоритет', stepsToReproduce: 'Шаги воспроизведения',
  expectedResult: 'Ожидаемый результат', actualResult: 'Фактический результат', deadline: 'Дедлайн',
  executor: 'Исполнитель', plannedRelease: 'Целевой релиз', deletedAt: 'Дата удаления',
  version: 'Версия', plannedDate: 'Планируемая дата', releasedAt: 'Дата публикации',
}

const assignmentHistoryStatuses = { ACTIVE: 'Активно', COMPLETED: labels.COMPLETED, CANCELLED: 'Отменено' }
const releaseLinkHistoryStatuses = { PLANNED: 'Запланировано', RELEASED: labels.RELEASED, CANCELLED: 'Отменено' }
const referenceHistoryTypes = { COMMIT: 'Commit', MR: 'Merge Request' }
const referenceFieldLabels = { type: 'Тип ссылки', url: 'URL ссылки', description: 'Описание ссылки' }
const uuidPattern = '[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}'
const contentHistoryField = new RegExp(`^(comment|attachment)\\.(${uuidPattern})$`, 'i')
const referenceHistoryField = new RegExp(`^reference\\.(${uuidPattern})\\.(type|url|description)$`, 'i')
const releaseLinkHistoryField = new RegExp(`^bug\\.(${uuidPattern})\\.status$`, 'i')

function describeHistoryField(fieldName: string, kind: 'bug' | 'release'): {
  label: string; values?: Record<string, string>
} {
  if (fieldName === 'status') return { label: historyFieldLabels.status, values: kind === 'bug' ? bugStatuses : releaseStatuses }
  if (kind === 'bug') {
    if (fieldName === 'priority') return { label: historyFieldLabels.priority, values: priorities }
    if (fieldName === 'assignmentStatus') return { label: historyFieldLabels.assignmentStatus, values: assignmentHistoryStatuses }
    const content = contentHistoryField.exec(fieldName)
    if (content) return { label: `${content[1].toLowerCase() === 'comment' ? 'Комментарий' : 'Вложение'} · ${content[2]}` }
    const reference = referenceHistoryField.exec(fieldName)
    if (reference) {
      const key = reference[2].toLowerCase() as keyof typeof referenceFieldLabels
      return { label: `${referenceFieldLabels[key]} · ${reference[1]}`, values: key === 'type' ? referenceHistoryTypes : undefined }
    }
  } else {
    const link = releaseLinkHistoryField.exec(fieldName)
    if (link) return { label: `Статус бага в релизе · ${link[1]}`, values: releaseLinkHistoryStatuses }
  }
  return { label: Object.hasOwn(historyFieldLabels, fieldName) ? historyFieldLabels[fieldName] : fieldName }
}

function historyValue(value: string | null, dictionary?: Record<string, string>) {
  if (value === null) return '—'
  return dictionary && Object.hasOwn(dictionary, value) ? dictionary[value] : value
}

export function History({ changes, kind, previewCount }: {
  changes: Change[]; kind: 'bug' | 'release'; previewCount?: number
}) {
  const [expanded, setExpanded] = useState(false)
  const [scrollable, setScrollable] = useState(false)
  const listId = useId()
  const listRef = useRef<HTMLUListElement>(null)
  const limited = previewCount !== undefined
  const hiddenCount = limited ? Math.max(0, changes.length - previewCount) : 0
  const showFullHistory = hiddenCount > 0 && expanded
  const entries = hiddenCount > 0 && !expanded ? changes.slice(0, previewCount) : changes

  useEffect(() => {
    const list = listRef.current
    if (!showFullHistory || !list) return
    const measure = () => setScrollable(list.scrollHeight > list.clientHeight)
    measure()
    const observer = new ResizeObserver(measure)
    observer.observe(list)
    return () => observer.disconnect()
  }, [showFullHistory, changes])

  if (changes.length === 0) return <p className="muted">История пока пуста.</p>

  return <>
    <ul id={listId} ref={listRef}
      className={`history${limited && !showFullHistory ? ' history-preview' : ''}`}
      tabIndex={(limited ? showFullHistory && scrollable : changes.length > 5) ? 0 : undefined}
      aria-label="Изменения">
      {entries.map(change => {
        const { label, values } = describeHistoryField(change.fieldName, kind)
        return <li key={change.id}>
          <img className="history-marker" src={`/design/history-${historyMarker(change)}.svg`} alt="" />
          <div><strong>{change.changedByFullName}</strong><time dateTime={change.changedAt}>{date(change.changedAt)}</time></div>
          <p><strong>{label}</strong></p>
          <p className="muted preserve">{historyValue(change.oldValue, values)} → {historyValue(change.newValue, values)}</p>
        </li>
      })}
    </ul>
    {hiddenCount > 0 && <div className="history-controls">
      <button type="button" className="button" aria-expanded={showFullHistory} aria-controls={listId} onClick={() => {
        if (showFullHistory && listRef.current) listRef.current.scrollTop = 0
        setExpanded(!showFullHistory)
      }}>
        {showFullHistory ? 'Свернуть историю' : `Показать ещё ${hiddenCount}`}
        <svg width="16" height="16" viewBox="0 0 16 16" fill="none" stroke="currentColor"
          strokeWidth="1.5" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
          <path d={showFullHistory ? 'm4 10 4-4 4 4' : 'm4 6 4 4 4-4'} />
        </svg>
      </button>
    </div>}
  </>
}
