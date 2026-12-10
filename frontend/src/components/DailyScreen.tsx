import type { DailyQuestion, DailyResponse } from '../api'
import { ReelMeter } from './Award'

interface Props {
  daily: DailyResponse
  onPlay: (q: DailyQuestion) => void
}

const STATE_LABEL: Record<DailyQuestion['state'], string> = {
  NOT_STARTED: 'Not started',
  IN_PROGRESS: 'In progress',
  SOLVED: 'Solved',
  EXPIRED: "Time's up",
}

/** Questions are played in order, so only the first unfinished one can be played. */
export function nextPlayable(daily: DailyResponse): DailyQuestion | undefined {
  return daily.questions.find((q) => q.state === 'NOT_STARTED' || q.state === 'IN_PROGRESS')
}

export function DailyScreen({ daily, onPlay }: Props) {
  const next = nextPlayable(daily)
  const total = daily.questions.reduce((sum, q) => sum + (q.points ?? 0), 0)
  const done = daily.questions.filter((q) => q.state === 'SOLVED' || q.state === 'EXPIRED').length
  const date = new Date(daily.date + 'T00:00:00').toLocaleDateString(undefined, {
    weekday: 'long',
    month: 'long',
    day: 'numeric',
  })

  return (
    <section className="daily">
      <div className="daily-head">
        <div>
          <h2>{date}</h2>
          <p className="muted">
            {done} of {daily.questions.length} played
          </p>
        </div>
        <div className="score">
          <div>
            <span className="score-value">{total}</span>
            <span className="muted small">points</span>
          </div>
          <ReelMeter total={total} />
        </div>
      </div>

      {next ? (
        <button className="primary big" onClick={() => onPlay(next)}>
          {next.state === 'IN_PROGRESS' ? 'Resume' : done === 0 ? 'Start' : 'Continue'} · question {next.position}
        </button>
      ) : (
        <p className="done">All done for today. Come back tomorrow for 7 new questions.</p>
      )}

      <ol className="qlist">
        {daily.questions.map((q) => {
          const finished = q.state === 'SOLVED' || q.state === 'EXPIRED'
          return (
            <li key={q.id} className={`qcard ${q.state.toLowerCase()}${q === next ? ' next' : ''}`}>
              <span className="qnum">{q.position}</span>
              {/* the text stays hidden until the question is started: reading it starts the clock */}
              <span className="qtext">{finished ? q.text : <em className="muted">Hidden until you start · {q.acceptedType}</em>}</span>
              <span className="qstate">
                {q.state === 'SOLVED' ? `+${q.points}` : STATE_LABEL[q.state]}
              </span>
            </li>
          )
        })}
      </ol>

      <details className="rules">
        <summary>How to play</summary>
        <ul>
          <li>7 questions a day, the same for everyone, played in order.</li>
          <li>30 seconds each. Answer by picking a movie, show or person from the search box.</li>
          <li>A wrong guess adds 2 seconds (up to 5 times). Guessing is unlimited.</li>
          <li>Many answers can be right. The fewer players who pick yours, the more points you get (10 to 100).</li>
          <li>Crowd favourites barely move the statuette. Deep cuts send it falling. 700 is the bottom of the reel.</li>
        </ul>
      </details>
    </section>
  )
}
