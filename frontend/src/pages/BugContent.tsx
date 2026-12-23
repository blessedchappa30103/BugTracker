import { useState } from 'react'
import { downloadAttachment, get, mutate } from '../api/client'
import type { Attachment, Comment, Reference, ReferenceData, ReferenceType, Verification } from '../api/types'
import { Badge, Card, date, ExternalLink, field, Form, LimitedTextarea, ResourceStatus, useAction, useResource } from '../components/WorkspaceUI'

const attachmentExtensions = ['.png', '.jpg', '.jpeg', '.webp', '.gif', '.pdf', '.txt', '.log', '.csv', '.json', '.xml', '.zip', '.mp4', '.webm']
const maxAttachmentSize = 20 * 1024 * 1024

function attachmentError(file: File | null) {
  if (!file?.size) return 'Выберите непустой файл.'
  if (file.size > maxAttachmentSize) return 'Максимальный размер файла — 20 МиБ.'
  if (file.name.length > 255) return 'Имя файла должно содержать не более 255 символов.'
  const dot = file.name.lastIndexOf('.')
  if (dot <= 0 || !attachmentExtensions.includes(file.name.slice(dot).toLowerCase())) {
    return 'Недопустимый формат файла. Выберите файл с одним из разрешённых расширений.'
  }
  return ''
}

export function BugDiscussion({ path, editable, userId, reloadHistory }: {
  path: string; editable: boolean; userId: string; reloadHistory: () => void
}) {
  const [editing, setEditing] = useState('')
  const [fileError, setFileError] = useState('')
  const comments = useResource(path + '/comments', () => get<Comment[]>(path + '/comments'))
  const attachments = useResource(path + '/attachments', () => get<Attachment[]>(path + '/attachments'))
  const download = useAction()
  return <>
    <Card title="Вложения">
      <ResourceStatus resource={attachments} />
      {attachments.data?.length === 0 && <p className="muted">Вложений пока нет.</p>}
      {download.error && <p className="error-message" role="alert">{download.error}</p>}
      <ul className="attachment-list">{attachments.data?.map(item => <li key={item.id}>
        <button className="button" disabled={download.pending} onClick={() => void download.run(
          () => downloadAttachment(item.id, item.fileName))}>{item.fileName}</button>
        <small>{new Intl.NumberFormat('ru-RU').format(item.fileSize)} Б · {item.uploadedByFullName} · {date(item.uploadedAt)}</small>
      </li>)}</ul>
      {editable && <Form label="Загрузить файл" after={() => { attachments.reload(); reloadHistory() }} onSave={data => {
        const file = data.get('file')
        const error = attachmentError(file instanceof File ? file : null)
        if (error) throw new Error(error)
        return mutate(path + '/attachments', 'POST', data)
      }}>
        <label>Файл до 20 МиБ<input type="file" name="file" required accept={attachmentExtensions.join(',')}
          aria-invalid={!!fileError} aria-describedby={fileError ? 'attachment-formats attachment-error' : 'attachment-formats'}
          onChange={event => {
            const input = event.currentTarget
            const file = input.files?.[0]
            const error = file ? attachmentError(file) : ''
            if (error) input.value = ''
            setFileError(error)
          }} /></label>
        <small id="attachment-formats" className="muted">{attachmentExtensions.join(', ')}</small>
        {fileError && <p id="attachment-error" className="error-message" role="alert">{fileError}</p>}
      </Form>}
    </Card>
    <Card title="Комментарии">
      <ResourceStatus resource={comments} />
      {comments.data?.length === 0 && <p className="muted">Комментариев пока нет.</p>}
      <ul className="record-list">{comments.data?.map(item => <li key={item.id}>
        <div className="card-heading"><strong>{item.authorFullName}</strong><time>{date(item.createdAt)}</time></div>
        <p className="preserve">{item.content}</p>
        {item.updatedAt && <small className="muted">Изменён {date(item.updatedAt)}</small>}
        {editable && item.authorId === userId && <button className="button" onClick={() => setEditing(editing === item.id ? '' : item.id)}>Редактировать комментарий</button>}
        {editable && editing === item.id && <Form onSave={data => mutate(`/api/comments/${item.id}`, 'PUT', { content: field(data, 'content') })}
          after={() => { setEditing(''); comments.reload(); reloadHistory() }}>
          <LimitedTextarea label="Комментарий" name="content" defaultValue={item.content} maxLength={5000} required />
        </Form>}
      </li>)}</ul>
      {editable && <Form label="Отправить комментарий" after={() => { comments.reload(); reloadHistory() }}
        onSave={data => mutate(path + '/comments', 'POST', { content: field(data, 'content') })}>
        <LimitedTextarea label="Новый комментарий" name="content" maxLength={5000} placeholder="Добавить комментарий…" required />
      </Form>}
    </Card>
  </>
}

export function BugReferences({ path, editable, reloadHistory }: { path: string; editable: boolean; reloadHistory: () => void }) {
  const resource = useResource(path + '/references', () => get<Reference[]>(path + '/references'))
  const [editing, setEditing] = useState('')
  function referenceForm(reference?: Reference) {
    return <Form label={reference ? 'Сохранить ссылку' : 'Добавить ссылку'} after={() => {
      setEditing(''); resource.reload(); reloadHistory()
    }} onSave={data => {
      const values: ReferenceData = {
        type: field(data, 'type') as ReferenceType, url: field(data, 'url'), description: field(data, 'description') || null,
      }
      return reference ? mutate(`/api/references/${reference.id}`, 'PUT', values) : mutate(path + '/references', 'POST', values)
    }}>
      <label>Тип ссылки<select name="type" defaultValue={reference?.type ?? 'COMMIT'}>
        <option value="COMMIT">Commit</option><option value="MR">Merge Request</option>
      </select></label>
      <label>URL<input type="url" name="url" required maxLength={255} defaultValue={reference?.url} placeholder="https://git.example.com/…" /></label>
      <label>Описание<input name="description" maxLength={255} defaultValue={reference?.description ?? ''} /></label>
    </Form>
  }
  return <Card title="Commit / Merge Request">
    <ResourceStatus resource={resource} />
    {resource.data?.length === 0 && <p className="muted">Ссылок пока нет.</p>}
    <ul className="record-list">{resource.data?.map(reference => <li key={reference.id}>
      <div><Badge value={reference.type} /> <ExternalLink url={reference.url} /></div>
      {reference.description && <p className="preserve">{reference.description}</p>}
      <small className="muted">{reference.creatorFullName} · {date(reference.addedAt)}</small>
      {editable && <button className="button" onClick={() => setEditing(editing === reference.id ? '' : reference.id)}>Редактировать ссылку</button>}
      {editable && editing === reference.id && referenceForm(reference)}
    </li>)}</ul>
    {editable && referenceForm()}
  </Card>
}

export function VerificationHistory({ entries }: { entries: Verification[] }) {
  return <Card title="История проверок">
    {entries.length === 0 ? <p className="muted">Проверок пока нет.</p> : <ul className="record-list">{entries.map(item => <li key={item.id}>
      <div className="card-heading"><Badge value={item.result} /><time>{date(item.verifiedAt)}</time></div>
      <p>{item.testerFullName}</p>{item.comment && <p className="preserve">{item.comment}</p>}
    </li>)}</ul>}
  </Card>
}
