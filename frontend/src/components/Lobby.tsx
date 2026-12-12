import type { DailyQuestion, DailyResponse } from '../api'
import { tierFor } from '../game/tiers'
import { TierBadge } from './TierBadge'

/** Prompts are played in order: the first one that isn't finished is the one to play. */
export function nextPlayable(daily: DailyResponse): DailyQuestion | undefined {
  return daily.questions.find((q) => q.state === 'NOT_STARTED' || q.state === 'IN_PROGRESS')
}

export function totalPoints(daily: DailyResponse): number {
  return daily.questions.reduce((sum, q) => sum + (q.points ?? 0), 0)
}

function formatDate(date: string, style: 'long' | 'short' = 'long'): string {
  return new Date(date + 'T00:00:00').toLocaleDateString(undefined, style === 'long'
    ? { weekday: 'long', month: 'long', day: 'numeric' }
    : { weekday: 'short', month: 'short', day: 'numeric' })
}

interface HomeProps {
  daily: DailyResponse
  onStart: () => void
  onLeaderboard: () => void
}

/**
 * The start screen. Once the player rolls film, the prompts run back to back with no way to
 * stop, so there is deliberately no list of prompts here.
 */
export function Lobby({ daily, onStart, onLeaderboard }: HomeProps) {
  const next = nextPlayable(daily)
  const count = daily.questions.length
  const played = count - daily.questions.filter((q) => q.state === 'NOT_STARTED').length
  const total = totalPoints(daily)

  return (
    <section className="home" aria-labelledby="home-title">
      <p className="eyebrow">{formatDate(daily.date)}</p>
      <h2 id="home-title" className="home-title">
        Tonight's premiere
      </h2>
      <p className="home-sub">
        {count} movie prompts · 30 seconds each · rarer answers win bigger awards
      </p>

      {played > 0 && (
        <div className="home-progress">
          <div>
            <div className="hud-label">Box office</div>
            <div className="hud-value">{total}</div>
          </div>
          <div>
            <div className="hud-label">Played</div>
            <div className="hud-value">
              {played}/{count}
            </div>
          </div>
        </div>
      )}

      {next && (
        <button className="primary big" onClick={onStart}>
          ▶ Roll film
        </button>
      )}
      <div className="home-links">
        <button className="link" onClick={onLeaderboard}>
          Today's leaderboard
        </button>
      </div>

      <div className="rules panel">
        <h3>How it plays</h3>
        <ol>
          <li>{count} prompts a day, the same for everyone.</li>
          <li>Answer each one by picking a title or a name from the search. 30 seconds a prompt.</li>
          <li>A wrong pick adds 2 seconds, up to 5 times. Keep guessing.</li>
          <li>The answer half the room gives barely counts. The one nobody thought of wins Best Picture.</li>
          <li>Once the film rolls there is no pause and no going back.</li>
        </ol>
      </div>
      <p className="credit-line">
        Movie and TV data from <a href="https://www.themoviedb.org/" target="_blank" rel="noreferrer">TMDB</a>.
        This product uses the TMDB API but is not endorsed or certified by TMDB.
      </p>
    </section>
  )
}

/** After the last prompt: the day as closing credits. */
export function Summary({ daily, onLeaderboard }: { daily: DailyResponse; onLeaderboard: () => void }) {
  const total = totalPoints(daily)
  const solved = daily.questions.filter((q) => q.state === 'SOLVED').length

  return (
    <section className="summary" aria-labelledby="summary-title">
      <p className="eyebrow">{formatDate(daily.date)}</p>
      <h2 id="summary-title" className="home-title">
        That's a wrap
      </h2>

      <div className="box-office">
        <div className="box-office-value">{total}</div>
        <div className="muted">
          box office · {solved} of {daily.questions.length} answered
        </div>
      </div>

      <ol className="credits">
        {daily.questions.map((q) => {
          const tier = tierFor(q.state === 'SOLVED' ? (q.points ?? 0) : null)
          return (
            <li key={q.id} className={q.state === 'SOLVED' ? 'solved' : 'missed'}>
              <TierBadge tier={tier} />
              <span className="credits-text">
                {q.text}
                <span className="credits-sub">{tier.name}</span>
              </span>
              <span className="credits-points">{q.state === 'SOLVED' ? `+${q.points}` : "time's up"}</span>
            </li>
          )
        })}
      </ol>

      <div className="summary-actions">
        <button className="primary big" onClick={onLeaderboard}>
          See today's leaderboard
        </button>
        <p className="muted small">New prompts at midnight.</p>
      </div>
    </section>
  )
}
