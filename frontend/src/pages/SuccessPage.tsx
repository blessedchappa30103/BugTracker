import { Link, Navigate, useLocation } from 'react-router-dom'

export function SuccessPage() {
  const { state } = useLocation()
  const operation = (state as { operation?: unknown } | null)?.operation
  if (operation !== 'register' && operation !== 'login') return <Navigate to="/login" replace />
  return <div className="success-content">
    <div className="success-icon"><svg viewBox="0 0 32 32" fill="none" aria-hidden="true"><path d="m8 16 5 5L24 10" /></svg></div>
    <h1>{operation === 'register' ? 'Вы успешно зарегистрировались!' : 'Вы успешно вошли!'}</h1>
    <p className="form-description">{operation === 'register' ? 'Аккаунт создан. Теперь вы можете войти в BugTracker.' : 'Добро пожаловать в BugTracker'}</p>
    {operation === 'register' ? <Link className="primary-button" to="/login">Перейти ко входу</Link> : <p className="development-note">Основная функциональность приложения находится в разработке.</p>}
  </div>
}
