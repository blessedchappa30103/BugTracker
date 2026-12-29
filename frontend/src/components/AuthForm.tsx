import { useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { login, register } from '../api/auth'
import { rejectMultilineNamePaste, validate } from '../validation'
import type { FormErrors, FormValues } from '../validation'

export function AuthForm({ registration = false }: { registration?: boolean }) {
  const navigate = useNavigate()
  const [values, setValues] = useState<FormValues>({ fullName: '', email: '', password: '' })
  const [errors, setErrors] = useState<FormErrors>({})
  const [error, setError] = useState('')
  const [visible, setVisible] = useState(false)
  const [loading, setLoading] = useState(false)
  const pending = useRef(false)
  const formRef = useRef<HTMLFormElement>(null)

  function update(name: keyof FormValues, value: string) {
    setValues(previous => ({ ...previous, [name]: value }))
    setErrors(previous => ({ ...previous, [name]: undefined }))
    setError('')
  }

  async function submit(event: FormEvent) {
    event.preventDefault()
    if (pending.current) return
    const nextErrors = validate(values, registration)
    setErrors(nextErrors)
    setError('')
    const firstError = Object.keys(nextErrors)[0]
    if (firstError) {
      formRef.current?.querySelector<HTMLInputElement>(`[name="${firstError}"]`)?.focus()
      return
    }
    pending.current = true
    setLoading(true)
    try {
      const credentials = { email: values.email.trim(), password: values.password }
      if (registration) await register({ ...credentials, fullName: values.fullName })
      else await login(credentials)
      navigate(registration ? '/success' : '/projects', { state: { operation: 'register' }, replace: true })
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : 'Произошла ошибка. Повторите попытку.')
    } finally {
      pending.current = false
      setLoading(false)
    }
  }

  return <>
    <h1>{registration ? 'Создать аккаунт' : 'Добро пожаловать'}</h1>
    <p className="form-description">{registration ? 'Зарегистрируйтесь в BugTracker' : 'Войдите в свою учётную запись'}</p>
    <form ref={formRef} className="auth-form" onSubmit={submit} noValidate aria-busy={loading} aria-label={registration ? 'Регистрация в BugTracker' : 'Вход в BugTracker'}>
      {registration && <div className="field">
        <label htmlFor="fullName">ФИО</label>
        <input id="fullName" name="fullName" autoComplete="name" placeholder="Иван Иванов" value={values.fullName} onChange={e => update('fullName', e.target.value)} onPaste={rejectMultilineNamePaste} required disabled={loading} aria-invalid={!!errors.fullName} aria-describedby={errors.fullName ? 'fullName-error' : undefined} />
        {errors.fullName && <span id="fullName-error" className="field-error">{errors.fullName}</span>}
      </div>}
      <div className="field">
        <label htmlFor="email">Email</label>
        <input id="email" name="email" type="email" autoComplete="email" autoCapitalize="none" spellCheck={false} placeholder="name@example.com" maxLength={150} required disabled={loading} value={values.email} onChange={e => update('email', e.target.value)} aria-invalid={!!errors.email} aria-describedby={errors.email ? 'email-error' : undefined} />
        {errors.email && <span id="email-error" className="field-error">{errors.email}</span>}
      </div>
      <div className="field">
        <label htmlFor="password">Пароль</label>
        <div className="password-input">
          <input id="password" name="password" type={visible ? 'text' : 'password'} autoComplete={registration ? 'new-password' : 'current-password'} placeholder={registration ? 'Минимум 8 символов' : '••••••••••••'} required disabled={loading} value={values.password} onChange={e => update('password', e.target.value)} aria-invalid={!!errors.password} aria-describedby={errors.password ? 'password-error' : registration ? 'password-hint' : undefined} />
          <button type="button" className="password-toggle" onClick={() => setVisible(!visible)} aria-label={visible ? 'Скрыть пароль' : 'Показать пароль'} aria-pressed={visible}><span aria-hidden="true">{visible ? '◎' : '◉'}</span></button>
        </div>
        {errors.password ? <span id="password-error" className="field-error">{errors.password}</span> : registration && <span id="password-hint" className="field-hint">Минимум 8 символов · не более 72 байт UTF-8</span>}
      </div>
      {error && <div className="error-message" role="alert">{error}</div>}
      <div className="sr-only" aria-live="polite">{Object.values(errors).filter(Boolean).join(' ')}</div>
      <button className="primary-button" type="submit" disabled={loading}>{loading ? <><span className="spinner" />{registration ? 'Создаём аккаунт…' : 'Входим…'}</> : (registration ? 'Зарегистрироваться' : 'Войти')}</button>
    </form>
    <div className="auth-switch">{registration ? 'Уже есть аккаунт?' : 'Нет аккаунта?'} <Link to={registration ? '/login' : '/register'}>{registration ? 'Войти' : 'Зарегистрироваться'}</Link></div>
  </>
}
