import { useEffect, useState } from 'react'
import { api, ApiError, type LeaderboardEntry, type LeaderboardResponse } from '../api'

type Scope = 'daily' | 'all-time'

/** Shifts an ISO date (YYYY-MM-DD) by whole days without time-zone surprises. */
function shiftDate(date: string, days: number): string {
  const d = new Date(date + 'T00:00:00Z')
  d.setUTCDate(d.getUTCDate() + days)
  return d.toISOString().slice(0, 10)
}

function formatDate(date: string): string {
  return new Date(date + 'T00:00:00').toLocaleDateString(undefined, { weekday: 'short', month: 'short', day: 'numeric' })
}

interface Props {
  today: string
  signedIn: boolean
  onSignIn: () => void
}

/** The billing: top players of a day or of all time. Registered players only. */
export function Leaderboard({ today, signedIn, onSignIn }: Props) {
  const [scope, setScope] = useState<Scope>('daily')
  const [date, setDate] = useState(today)
  const [board, setBoard] = useState<LeaderboardResponse | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    let cancelled = false
    setBoard(null)
    setError(null)
    const load = scope === 'daily' ? api.leaderboardDaily(date) : api.leaderboardAllTime()
    load
      .then((b) => !cancelled && setBoard(b))
      .catch((e: unknown) => !cancelled && setError(e instanceof ApiError ? e.message : 'Could not load the leaderboard'))
    return () => {
      cancelled = true
    }
  }, [scope, date])

  const youOutsideTop = board?.you && !board.entries.some((e) => e.you)

  return (
    <section className="leaderboard">
      <p className="eyebrow">Top billing</p>
      <h2 className="lobby-title">Leaderboard</h2>

      <div className="tabs board-tabs">
        <button type="button" className={scope === 'daily' ? 'on' : ''} onClick={() => setScope('daily')}>
          Daily
        </button>
        <button type="button" className={scope === 'all-time' ? 'on' : ''} onClick={() => setScope('all-time')}>
          All time
        </button>
      </div>

      {scope === 'daily' && (
        <div className="day-picker">
          <button className="link" onClick={() => setDate((d) => shiftDate(d, -1))} aria-label="Previous day">
            ‹
          </button>
          <span>{date === today ? 'Today' : formatDate(date)}</span>
          <button
            className="link"
            onClick={() => setDate((d) => shiftDate(d, 1))}
            disabled={date >= today}
            aria-label="Next day"
          >
            ›
          </button>
        </div>
      )}

      {error && <p className="error">{error}</p>}
      {!error && !board && <p className="muted">Loading…</p>}

      {board && (
        <>
          <p className="muted small">
            {board.players} {board.players === 1 ? 'player' : 'players'}
            {scope === 'daily' && (board.finalized ? ' · final' : ' · provisional until the day ends')}
          </p>

          {board.entries.length === 0 ? (
            <p className="muted center-text">Nobody on the board yet.</p>
          ) : (
            <table className="board">
              <thead>
                <tr>
                  <th>#</th>
                  <th className="name">Player</th>
                  <th>Solved</th>
                  {scope === 'all-time' && <th>Days</th>}
                  <th>Points</th>
                </tr>
              </thead>
              <tbody>
                {board.entries.map((e, i) => (
                  <Row key={i} e={e} allTime={scope === 'all-time'} />
                ))}
                {youOutsideTop && (
                  <>
                    <tr className="gap">
                      <td colSpan={scope === 'all-time' ? 5 : 4}>⋮</td>
                    </tr>
                    <Row e={board.you!} allTime={scope === 'all-time'} />
                  </>
                )}
              </tbody>
            </table>
          )}
        </>
      )}

      {!signedIn && (
        <div className="board-cta">
          <span>Only signed-in players appear here.</span>
          <button className="primary" onClick={onSignIn}>
            Sign in to get billed
          </button>
        </div>
      )}
    </section>
  )
}

function Row({ e, allTime }: { e: LeaderboardEntry; allTime: boolean }) {
  return (
    <tr className={e.you ? 'you' : ''}>
      <td className="rank">{e.rank <= 3 ? ['🥇', '🥈', '🥉'][e.rank - 1] : e.rank}</td>
      <td className="name">
        {e.displayName}
        {e.you && <span className="you-tag">you</span>}
      </td>
      <td>{e.solved}</td>
      {allTime && <td>{e.days}</td>}
      <td className="pts">{e.points}</td>
    </tr>
  )
}
