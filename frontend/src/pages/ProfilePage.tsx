import { useNavigate } from 'react-router-dom'
import { changePassword } from '../api/auth'
import { useSessionUser } from '../components/RequireSession'
import { Badge, Card, Form, PageHeading } from '../components/WorkspaceUI'

export function ProfilePage() {
  const user = useSessionUser()
  const navigate = useNavigate()
  return <>
    <PageHeading title="Профиль" description={user.fullName} />
    <div className="detail-columns">
      <Card title="Учётная запись">
        <dl className="facts"><div><dt>Имя</dt><dd>{user.fullName}</dd></div>
          <div><dt>Email</dt><dd>{user.email}</dd></div>
          <div><dt>Системная роль</dt><dd><Badge value={user.role} /></dd></div>
          <div><dt>ID пользователя</dt><dd><code>{user.id}</code></dd></div>
        </dl>
      </Card>
      <Card title="Смена пароля">
        <p className="muted">После смены пароля потребуется заново войти в аккаунт.</p>
        <Form label="Сменить пароль" onSave={data => {
          const oldPassword = String(data.get('oldPassword'))
          const newPassword = String(data.get('newPassword'))
          if (new TextEncoder().encode(newPassword).length > 72) throw new Error('Новый пароль должен занимать не более 72 байт UTF-8.')
          return changePassword(oldPassword, newPassword)
        }} after={() => navigate('/login', { replace: true, state: { notice: 'Пароль изменён. Войдите с новым паролем.' } })}>
          <label>Текущий пароль<input type="password" name="oldPassword" autoComplete="current-password" required /></label>
          <label>Новый пароль<input type="password" name="newPassword" autoComplete="new-password" minLength={8} required /></label>
        </Form>
      </Card>
    </div>
  </>
}
