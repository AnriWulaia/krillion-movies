import { useCallback, useEffect, useState } from 'react'
import { api, ApiError, resetPlayerId, syncClock, type DailyQuestion, type DailyResponse, type User } from './api'
import { AuthDialog } from './components/AuthDialog'
import { DailyScreen, nextPlayable } from './components/DailyScreen'
import { QuestionScreen } from './components/QuestionScreen'

type View = { kind: 'daily' } | { kind: 'question'; question: DailyQuestion }

export function App() {
  const [user, setUser] = useState<User | null>(null)
  const [daily, setDaily] = useState<DailyResponse | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [view, setView] = useState<View>({ kind: 'daily' })
  const [authOpen, setAuthOpen] = useState(false)

  const loadDaily = useCallback(async (): Promise<DailyResponse | null> => {
    try {
      const d = await api.daily()
      syncClock(d.serverTime)
      setDaily(d)
      setError(null)
      return d
    } catch (e) {
      setError(e instanceof ApiError ? e.message : 'Could not reach the server')
      return null
    }
  }, [])

  useEffect(() => {
    // 401 just means "not logged in"
    api.me().then(setUser).catch(() => setUser(null))
    void loadDaily()
  }, [loadDaily])

  async function backToDaily() {
    setView({ kind: 'daily' })
    await loadDaily()
  }

  async function goNext() {
    const d = await loadDaily()
    const next = d && nextPlayable(d)
    setView(next ? { kind: 'question', question: next } : { kind: 'daily' })
  }

  async function signedIn(u: User) {
    setUser(u)
    setAuthOpen(false)
    setView({ kind: 'daily' })
    await loadDaily()
  }

  async function logout() {
    try {
      await api.logout()
    } finally {
      resetPlayerId()
      setUser(null)
      setView({ kind: 'daily' })
      await loadDaily()
    }
  }

  return (
    <div className="app">
      <header className="topbar">
        <h1 className="logo" onClick={() => void backToDaily()}>
          <span className="marquee">Krillion</span>
          <span className="logo-sub">Movies · the daily premiere</span>
        </h1>
        <div className="account">
          {user ? (
            <>
              <span className="muted">{user.displayName}</span>
              <button className="link" onClick={() => void logout()}>
                Sign out
              </button>
            </>
          ) : (
            <button className="ghost" onClick={() => setAuthOpen(true)}>
              Sign in
            </button>
          )}
        </div>
      </header>

      <main>
        {error && !daily && <p className="error center">{error}</p>}
        {!error && !daily && <p className="muted center">Loading…</p>}
        {daily && view.kind === 'daily' && (
          <DailyScreen daily={daily} onPlay={(q) => setView({ kind: 'question', question: q })} />
        )}
        {daily && view.kind === 'question' && (
          <QuestionScreen
            key={view.question.id}
            question={view.question}
            isLast={view.question.position === daily.questions.length}
            onNext={() => void goNext()}
            onBack={() => void backToDaily()}
          />
        )}
      </main>

      {authOpen && <AuthDialog onClose={() => setAuthOpen(false)} onSignedIn={(u) => void signedIn(u)} />}
    </div>
  )
}
