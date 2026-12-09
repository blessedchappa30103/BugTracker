import { useLocation } from 'react-router-dom'
import { AuthForm } from '../components/AuthForm'

export function LoginPage() {
  const { state } = useLocation()
  return <>
    {typeof state?.notice === 'string' && <p className="notice" role="status">{state.notice}</p>}
    <AuthForm />
  </>
}
