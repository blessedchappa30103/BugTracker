import type { ReactNode } from 'react'
import { Link } from 'react-router-dom'

export function AuthLayout({ children }: { children: ReactNode }) {
  return <main className="app-shell">
    <section className="auth-card" aria-label="BugTracker">
      <header className="brand-header">
        <Link className="brand" to="/login" aria-label="BugTracker — вход">BugTracker</Link>
        <div className="brand-accent" aria-hidden="true" />
      </header>
      {children}
    </section>
  </main>
}
