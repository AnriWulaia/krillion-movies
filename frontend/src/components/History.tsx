import { useEffect, useState } from 'react'
import { api, ApiError, type HistoryResponse } from '../api'

function formatDate(date: string): string {
  return new Date(date + 'T00:00:00').toLocaleDateString(undefined, { weekday: 'short', month: 'short', day: 'numeric' })
}

/** A signed-in player's past days: lifetime numbers on top, then each day like closing credits. */
export function History() {
  const [data, setData] = useState<HistoryResponse | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    api
      .history(30)
      .then(setData)
      .catch((e: unknown) => setError(e instanceof ApiError ? e.message : 'Could not load your history'))
  }, [])

  if (error) return <p className="error center">{error}</p>
  if (!data) return <p className="muted center">Loading…</p>

  const s = data.summary
  return (
    <section className="history">
      <p className="eyebrow">Your filmography</p>
      <h2 className="lobby-title">History</h2>

      <div className="stats">
        <Stat label="days played" value={s.daysPlayed} />
        <Stat label="total points" value={s.totalPoints} />
        <Stat label="per day" value={s.averagePerDay} />
        <Stat label="best day" value={s.bestDay ? s.bestDay.points : '–'} sub={s.bestDay ? formatDate(s.bestDay.date) : undefined} />
      </div>

      {data.days.length === 0 && <p className="muted center-text">No games yet. Today's premiere is waiting.</p>}

      {data.days.map((day) => (
        <div key={day.date} className="history-day">
          <div className="history-day-head">
            <span className="history-date">{formatDate(day.date)}</span>
            <span className="muted small">
              {day.solved} of {day.questionCount} · {day.finalized ? 'final' : 'provisional'}
            </span>
            <span className="history-points">{day.points}</span>
          </div>
          <ol className="credits">
            {day.questions.map((q) => (
              <li key={q.position} className={q.state === 'SOLVED' ? 'solved' : 'missed'}>
                <span className="credits-text">
                  {q.text}
                  {q.answer && <span className="credits-answer"> — {q.answer.title}</span>}
                </span>
                <span className="credits-points">
                  {q.state === 'SOLVED' ? `+${q.points}` : q.state === 'IN_PROGRESS' ? 'playing' : "time's up"}
                </span>
              </li>
            ))}
          </ol>
        </div>
      ))}
    </section>
  )
}

function Stat({ label, value, sub }: { label: string; value: number | string; sub?: string }) {
  return (
    <div className="stat">
      <div className="stat-value">{value}</div>
      <div className="muted small">{label}</div>
      {sub && <div className="muted small">{sub}</div>}
    </div>
  )
}
