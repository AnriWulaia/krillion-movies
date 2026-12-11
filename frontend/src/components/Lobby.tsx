import type { DailyQuestion, DailyResponse } from '../api'
import { ReelMeter } from './Award'

/** Questions are played in order: the first one that isn't finished is the one to play. */
export function nextPlayable(daily: DailyResponse): DailyQuestion | undefined {
  return daily.questions.find((q) => q.state === 'NOT_STARTED' || q.state === 'IN_PROGRESS')
}

export function totalPoints(daily: DailyResponse): number {
  return daily.questions.reduce((sum, q) => sum + (q.points ?? 0), 0)
}

function formatDate(date: string): string {
  return new Date(date + 'T00:00:00').toLocaleDateString(undefined, { weekday: 'long', month: 'long', day: 'numeric' })
}

/**
 * The start screen. Once the player presses the button, the questions run back to back with no
 * way to stop, so there is deliberately no list of questions here.
 */
export function Lobby({ daily, onStart }: { daily: DailyResponse; onStart: () => void }) {
  const next = nextPlayable(daily)
  const played = daily.questions.length - daily.questions.filter((q) => q.state === 'NOT_STARTED').length
  const total = totalPoints(daily)

  return (
    <section className="lobby">
      <p className="eyebrow">{formatDate(daily.date)}</p>
      <h2 className="lobby-title">Today's premiere</h2>
      <p className="lobby-sub">
        {daily.questions.length} questions · 30 seconds each · rarer answers fall deeper
      </p>

      {played > 0 && (
        <div className="lobby-progress">
          <ReelMeter total={total} />
          <div>
            <div className="score-value">{total}</div>
            <div className="muted small">
              {played} of {daily.questions.length} played
            </div>
          </div>
        </div>
      )}

      {next && (
        <button className="primary big" onClick={onStart}>
          {played === 0 ? '▶ Roll film' : `▶ Continue · question ${next.position}`}
        </button>
      )}

      <div className="rules">
        <h3>How to play</h3>
        <ul>
          <li>The same {daily.questions.length} questions for everyone, every day.</li>
          <li>Once you start, the questions run back to back. No pausing, no going back.</li>
          <li>Answer by picking a movie, show or person from the search box.</li>
          <li>A wrong guess adds 2 seconds, up to 5 times. Guess as often as you like.</li>
          <li>Many answers can be right. The fewer players who pick yours, the more points (10 to 100).</li>
          <li>Crowd favourites barely move the statuette. Deep cuts send it falling. 700 is the bottom.</li>
        </ul>
      </div>
    </section>
  )
}

/** After the last question: the day's result. */
export function Summary({ daily, onLeaderboard }: { daily: DailyResponse; onLeaderboard: () => void }) {
  const total = totalPoints(daily)
  const solved = daily.questions.filter((q) => q.state === 'SOLVED').length

  return (
    <section className="summary">
      <p className="eyebrow">{formatDate(daily.date)}</p>
      <h2 className="lobby-title">That's a wrap</h2>

      <div className="lobby-progress">
        <ReelMeter total={total} />
        <div>
          <div className="score-value big">{total}</div>
          <div className="muted small">
            points · {solved} of {daily.questions.length} answered
          </div>
        </div>
      </div>

      <ol className="credits">
        {daily.questions.map((q) => (
          <li key={q.id} className={q.state === 'SOLVED' ? 'solved' : 'missed'}>
            <span className="credits-text">{q.text}</span>
            <span className="credits-points">{q.state === 'SOLVED' ? `+${q.points}` : "time's up"}</span>
          </li>
        ))}
      </ol>

      <button className="primary" onClick={onLeaderboard}>
        See today's leaderboard
      </button>
      <p className="muted center-text">New questions tomorrow.</p>
    </section>
  )
}
