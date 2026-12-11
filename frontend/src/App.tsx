import { lazy, Suspense, useCallback, useEffect, useRef, useState } from 'react'
import { api, ApiError, resetPlayerId, syncClock, type DailyQuestion, type DailyResponse, type User } from './api'
import { AuthDialog } from './components/AuthDialog'
import { CurtainIntro, introDue } from './components/CurtainIntro'
import { History } from './components/History'
import { Leaderboard } from './components/Leaderboard'
import { Lobby, Summary, nextPlayable, totalPoints } from './components/Lobby'
import { MenuPanel, type Destination } from './components/MenuPanel'
import { QuestionScreen } from './components/QuestionScreen'
import { EmptyState, ErrorState, LoadingState } from './components/States'
import { StatuetteDefs } from './components/Statuette'

/** Dev only: ?score=NN shows the result screen for that score. Compiled out of production builds. */
const ScorePreview = import.meta.env.DEV ? lazy(() => import('./dev/ScorePreview')) : null
const previewScore = import.meta.env.DEV ? new URLSearchParams(window.location.search).get('score') : null

type View =
  | { kind: 'lobby' }
  | { kind: 'question'; question: DailyQuestion }
  | { kind: 'summary' }
  | { kind: 'history' }
  | { kind: 'leaderboard' }

/**
 * Where to go for a given state of the day:
 * - a prompt with a running clock is resumed straight away (reloading the page doesn't pause it)
 * - everything finished shows the summary
 * - otherwise the start screen
 */
function route(d: DailyResponse): View {
  const running = d.questions.find((q) => q.state === 'IN_PROGRESS')
  if (running) return { kind: 'question', question: running }
  return nextPlayable(d) ? { kind: 'lobby' } : { kind: 'summary' }
}

const MENU_ICON = (
  <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" aria-hidden="true">
    <path d="M4 7h16M4 12h16M4 17h10" />
  </svg>
)

export function App() {
  const [user, setUser] = useState<User | null>(null)
  const [daily, setDaily] = useState<DailyResponse | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [view, setView] = useState<View>({ kind: 'lobby' })
  const [authOpen, setAuthOpen] = useState(false)
  const [menuOpen, setMenuOpen] = useState(false)
  const [intro, setIntro] = useState(false)
  const menuButton = useRef<HTMLButtonElement>(null)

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
      setError(e instanceof ApiError ? e.message : 'The server did not answer. Check that it is running, then try again.')
      return null
    }
  }, [])

  const reload = useCallback(async () => {
    const d = await loadDaily()
    if (d) {
      const v = route(d)
      setView(v)
      // the curtain opens on the first visit of the day, not in the middle of a running prompt
      if (v.kind === 'lobby' && introDue(d.date)) setIntro(true)
    }
  }, [loadDaily])

  useEffect(() => {
    if (previewScore !== null) return
    // 401 just means "not logged in"
    api.me().then(setUser).catch(() => setUser(null))
    void reload()
  }, [reload])

  /** Next from a result: the following prompt, or the summary after the last. */
  async function next() {
    const playedDate = dateRef.current
    const d = await loadDaily()
    if (!d) return
    window.scrollTo(0, 0)
    if (playedDate && d.date !== playedDate) {
      // the run crossed midnight: don't roll straight into the new day's first prompt
      setView(route(d))
      return
    }
    const n = nextPlayable(d)
    setView(n ? { kind: 'question', question: n } : { kind: 'summary' })
  }

  function start() {
    const n = daily && nextPlayable(daily)
    if (n) setView({ kind: 'question', question: n })
  }

  async function signedIn(u: User) {
    setUser(u)
    setAuthOpen(false)
    if (view.kind === 'leaderboard') {
      await loadDaily() // stay on the board: it reloads itself with your row marked
    } else {
      await reload() // the account may have its own progress today
    }
  }

  async function logout() {
    setMenuOpen(false)
    try {
      await api.logout()
    } finally {
      resetPlayerId()
      setUser(null)
      await reload()
    }
  }

  function go(to: Destination) {
    setMenuOpen(false)
    window.scrollTo(0, 0)
    if (to === 'today') {
      if (daily) setView(route(daily))
    } else {
      setView({ kind: to })
    }
  }

  const closeMenu = useCallback(() => {
    setMenuOpen(false)
    menuButton.current?.focus()
  }, [])
  const endIntro = useCallback(() => setIntro(false), [])

  const playing = view.kind === 'question'
  const current: Destination = view.kind === 'history' ? 'history' : view.kind === 'leaderboard' ? 'leaderboard' : 'today'

  return (
    <>
      <StatuetteDefs />
      <div className="house" aria-hidden="true">
        <div className="house-beam" />
        <div className="house-floor" />
        <div className="house-vignette" />
        <div className="house-grain" />
      </div>

      <div className="app">
        <header className="topbar">
          {/* no menu in the middle of a run: the only way out of a prompt is forward */}
          {playing || previewScore !== null ? (
            <span />
          ) : (
            <button ref={menuButton} className="icon-btn" onClick={() => setMenuOpen(true)} aria-label="Open menu" aria-expanded={menuOpen}>
              {MENU_ICON}
            </button>
          )}
          <button className="wordmark" onClick={() => go('today')} disabled={playing} aria-label="Krillion Movies, today's game">
            <span className="wordmark-name">Krillion</span>
            <span className="wordmark-sub">Movies · the daily premiere</span>
          </button>
          <div className="topbar-right">
            {!playing && !user && previewScore === null && (
              <button className="ghost" onClick={() => setAuthOpen(true)}>
                Sign in
              </button>
            )}
          </div>
        </header>

        <main>
          {ScorePreview && previewScore !== null ? (
            <Suspense fallback={<LoadingState />}>
              <ScorePreview raw={previewScore} />
            </Suspense>
          ) : (
            <>
              {error && !daily && <ErrorState message={error} onRetry={() => void reload()} />}
              {!error && !daily && <LoadingState label="Dimming the house lights" />}
              {daily && daily.questions.length === 0 && view.kind !== 'leaderboard' && view.kind !== 'history' && (
                <EmptyState title="No screening today">Today's prompts aren't ready yet. Check back in a few minutes.</EmptyState>
              )}
              {daily && daily.questions.length > 0 && view.kind === 'lobby' && (
                <Lobby daily={daily} onStart={start} onLeaderboard={() => go('leaderboard')} />
              )}
              {daily && view.kind === 'question' && (
                <QuestionScreen
                  key={view.question.id}
                  question={view.question}
                  total={daily.questions.length}
                  boxOffice={totalPoints(daily)}
                  onNext={() => void next()}
                />
              )}
              {daily && daily.questions.length > 0 && view.kind === 'summary' && (
                <Summary daily={daily} onLeaderboard={() => go('leaderboard')} />
              )}
              {view.kind === 'history' && user && <History />}
              {daily && view.kind === 'leaderboard' && (
                // keyed by user, so signing in reloads the board with "you" marked
                <Leaderboard key={user?.playerId ?? 'anonymous'} today={daily.date} signedIn={user !== null} onSignIn={() => setAuthOpen(true)} />
              )}
            </>
          )}
        </main>
      </div>

      {menuOpen && (
        <MenuPanel
          current={current}
          user={user}
          onGo={go}
          onSignIn={() => {
            setMenuOpen(false)
            setAuthOpen(true)
          }}
          onSignOut={() => void logout()}
          onClose={closeMenu}
        />
      )}
      {authOpen && <AuthDialog onClose={() => setAuthOpen(false)} onSignedIn={(u) => void signedIn(u)} />}
      {intro && daily && <CurtainIntro date={daily.date} onDone={endIntro} />}
    </>
  )
}
