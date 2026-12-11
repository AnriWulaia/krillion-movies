import { useCallback, useEffect, useRef, useState } from 'react'
import { api, ApiError, resetPlayerId, syncClock, type DailyQuestion, type DailyResponse, type User } from './api'
import { AuthDialog } from './components/AuthDialog'
import { History } from './components/History'
import { Leaderboard } from './components/Leaderboard'
import { Lobby, Summary, nextPlayable } from './components/Lobby'
import { QuestionScreen } from './components/QuestionScreen'

type View =
  | { kind: 'lobby' }
  | { kind: 'question'; question: DailyQuestion }
  | { kind: 'summary' }
  | { kind: 'history' }
  | { kind: 'leaderboard' }

/**
 * Where to go for a given state of the day:
 * - a question with a running clock is resumed straight away (reloading the page doesn't pause it)
 * - everything finished shows the summary
 * - otherwise the start screen
 */
function route(d: DailyResponse): View {
  const running = d.questions.find((q) => q.state === 'IN_PROGRESS')
  if (running) return { kind: 'question', question: running }
  return nextPlayable(d) ? { kind: 'lobby' } : { kind: 'summary' }
}

export function App() {
  const [user, setUser] = useState<User | null>(null)
  const [daily, setDaily] = useState<DailyResponse | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [view, setView] = useState<View>({ kind: 'lobby' })
  const [authOpen, setAuthOpen] = useState(false)

  // the date of the day being played, readable inside callbacks without re-creating them
  const dateRef = useRef<string | null>(null)

  const loadDaily = useCallback(async (): Promise<DailyResponse | null> => {
    try {
      let d: DailyResponse
      try {
        d = await api.daily()
      } catch (e) {
        // this browser's id belongs to an account whose session is gone (expired, or the
        // server restarted): continue as a new anonymous player until the user signs in again
        if (!(e instanceof ApiError) || e.code !== 'ACCOUNT_SIGN_IN_REQUIRED') throw e
        resetPlayerId()
        setUser(null)
        d = await api.daily()
      }
      syncClock(d.serverTime)
      dateRef.current = d.date
      setDaily(d)
      setError(null)
      return d
    } catch (e) {
      setError(e instanceof ApiError ? e.message : 'Could not reach the server')
      return null
    }
  }, [])

  const reload = useCallback(async () => {
    const d = await loadDaily()
    if (d) setView(route(d))
  }, [loadDaily])

  useEffect(() => {
    // 401 just means "not logged in"
    api.me().then(setUser).catch(() => setUser(null))
    void reload()
  }, [reload])

  /** After a question's result: straight into the next one, or the summary after the last. */
  const onQuestionFinished = useCallback(async () => {
    const playedDate = dateRef.current
    const d = await loadDaily()
    if (!d) return
    if (playedDate && d.date !== playedDate) {
      // the run crossed midnight: don't roll straight into the new day's first question
      setView(route(d))
      return
    }
    const next = nextPlayable(d)
    setView(next ? { kind: 'question', question: next } : { kind: 'summary' })
  }, [loadDaily])
  // stable, so QuestionScreen's auto-advance timer isn't restarted by unrelated re-renders
  const finishQuestion = useCallback(() => void onQuestionFinished(), [onQuestionFinished])

  function start() {
    const next = daily && nextPlayable(daily)
    if (next) setView({ kind: 'question', question: next })
  }

  async function signedIn(u: User) {
    setUser(u)
    setAuthOpen(false)
    if (view.kind === 'leaderboard') {
      await loadDaily()   // stay on the board: it reloads itself with your row marked
    } else {
      await reload()      // the account may have its own progress today
    }
  }

  async function logout() {
    try {
      await api.logout()
    } finally {
      resetPlayerId()
      setUser(null)
      await reload()
    }
  }

  const playing = view.kind === 'question'

  /** Back to today's game: the start screen, or the summary when the day is done. */
  function home() {
    if (daily) setView(route(daily))
  }

  return (
    <div className="app">
      <header className="topbar">
        <h1 className="logo" onClick={playing ? undefined : home} style={playing ? undefined : { cursor: 'pointer' }}>
          <span className="marquee">Krillion</span>
          <span className="logo-sub">Movies · the daily premiere</span>
        </h1>
        {/* no navigating and no account changes in the middle of a run */}
        {!playing && (
          <nav className="account">
            <button className={`link${view.kind === 'lobby' || view.kind === 'summary' ? ' on' : ''}`} onClick={home}>
              Today
            </button>
            <button
              className={`link${view.kind === 'leaderboard' ? ' on' : ''}`}
              onClick={() => setView({ kind: 'leaderboard' })}
            >
              Leaderboard
            </button>
            {user && (
              <button
                className={`link${view.kind === 'history' ? ' on' : ''}`}
                onClick={() => setView({ kind: 'history' })}
              >
                History
              </button>
            )}
            {user ? (
              <>
                <span className="muted user-name">{user.displayName}</span>
                <button className="link" onClick={() => void logout()}>
                  Sign out
                </button>
              </>
            ) : (
              <button className="ghost" onClick={() => setAuthOpen(true)}>
                Sign in
              </button>
            )}
          </nav>
        )}
      </header>

      <main>
        {error && !daily && <p className="error center">{error}</p>}
        {!error && !daily && <p className="muted center">Loading…</p>}
        {daily && view.kind === 'lobby' && <Lobby daily={daily} onStart={start} />}
        {daily && view.kind === 'question' && (
          <QuestionScreen
            key={view.question.id}
            question={view.question}
            total={daily.questions.length}
            onFinished={finishQuestion}
          />
        )}
        {daily && view.kind === 'summary' && (
          <Summary daily={daily} onLeaderboard={() => setView({ kind: 'leaderboard' })} />
        )}
        {view.kind === 'history' && user && <History />}
        {daily && view.kind === 'leaderboard' && (
          // keyed by user, so signing in reloads the board with "you" marked
          <Leaderboard
            key={user?.playerId ?? 'anonymous'}
            today={daily.date}
            signedIn={user !== null}
            onSignIn={() => setAuthOpen(true)}
          />
        )}
      </main>

      {authOpen && <AuthDialog onClose={() => setAuthOpen(false)} onSignedIn={(u) => void signedIn(u)} />}
    </div>
  )
}
