import { useEffect, useState } from 'react'
import { Navigate, Outlet, useOutletContext } from 'react-router-dom'
import { getCurrentUser } from '../api/auth'
import type { RegisteredUser } from '../api/auth'
import { ApiError } from '../api/client'
import { useResource, ResourceStatus } from './WorkspaceUI'

export function useSessionUser() {
  return useOutletContext<RegisteredUser>()
}

export function RequireSession() {
  const session = useResource('session', getCurrentUser)
  const { reload } = session
  useEffect(() => {
    function recheck() { reload() }
    window.addEventListener('focus', recheck)
    return () => window.removeEventListener('focus', recheck)
  }, [reload])
  const [ended, setEnded] = useState('')
  useEffect(() => {
    const onEnded = (event: Event) => setEnded((event as CustomEvent<string>).detail)
    window.addEventListener('bugtracker:session-ended', onEnded)
    return () => window.removeEventListener('bugtracker:session-ended', onEnded)
  }, [])
  const error = session.error
  if (ended || (error instanceof ApiError && error.sessionEnded)) {
    return <Navigate to="/login" state={{ notice: ended || error?.message }} replace />
  }
  if (!session.data) return <main className="app-shell"><div className="auth-card">
    <ResourceStatus resource={session} loading="Проверяем сессию…" />
  </div></main>
  return <Outlet context={session.data} />
}
