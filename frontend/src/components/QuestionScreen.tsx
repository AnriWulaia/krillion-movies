import { useCallback, useEffect, useState } from 'react'
import { api, ApiError, serverNow, syncClock, type DailyQuestion, type SearchResult } from '../api'
import { AwardDrop } from './Award'
import { SearchBox, resultKey } from './SearchBox'

const BASE_SECONDS = 30
/**
 * How long a time-out stays on screen before the game moves on by itself. It must be longer
 * than the server's 1 s grace period, or starting the next question would be refused.
 */
const RESULT_HOLD_EXPIRED_MS = 2600

/** For a correct answer: the statuette's fall (longer for rare answers), its landing, then a moment to read. */
function resultHoldSolvedMs(points: number): number {
  const depth = Math.min(1, Math.max(0, (points - 10) / 90))
  return Math.round((0.45 + depth * 0.95 + 0.45) * 1000) + 1900
}

type Phase =
  | { kind: 'loading' }
  | { kind: 'playing' }
  | { kind: 'solved'; points: number; sharePercent?: number }
  | { kind: 'expired' }
  | { kind: 'error'; message: string }

interface GuessRow {
  key: string
  title: string
  correct: boolean
}

interface Props {
  question: DailyQuestion
  total: number
  /** Called once the result has been shown: the parent moves on to the next question or the summary. */
  onFinished: () => void
}

/** One question, start to finish. There is no way out of it: the game moves on by itself. */
export function QuestionScreen({ question, total, onFinished }: Props) {
  const [phase, setPhase] = useState<Phase>({ kind: 'loading' })
  const [deadline, setDeadline] = useState(0)
  const [bonusesUsed, setBonusesUsed] = useState(0)
  const [maxBonuses, setMaxBonuses] = useState(5)
  const [guesses, setGuesses] = useState<GuessRow[]>([])
  const [submitting, setSubmitting] = useState(false)
  const [flash, setFlash] = useState<string | null>(null)
  const [now, setNow] = useState(serverNow())
  const [holdMs, setHoldMs] = useState<number | null>(null)

  // start (or resume) the attempt
  useEffect(() => {
    let cancelled = false
    api
      .start(question.id)
      .then((s) => {
        if (cancelled) return
        syncClock(s.serverTime)
        if (s.state === 'IN_PROGRESS') {
          setDeadline(Date.parse(s.deadlineAt!))
          setBonusesUsed(s.bonusesUsed ?? 0)
          setMaxBonuses(s.maxBonuses ?? 5)
          setNow(serverNow())
          setPhase({ kind: 'playing' })
        } else if (s.state === 'SOLVED') {
          setPhase({ kind: 'solved', points: s.points ?? 0 })
        } else {
          setPhase({ kind: 'expired' })
        }
      })
      .catch((e: unknown) => {
        if (!cancelled) setPhase({ kind: 'error', message: e instanceof ApiError ? e.message : 'Could not start' })
      })
    return () => {
      cancelled = true
    }
  }, [question.id])

  // tick the countdown while playing
  useEffect(() => {
    if (phase.kind !== 'playing') return
    const id = setInterval(() => setNow(serverNow()), 100)
    return () => clearInterval(id)
  }, [phase.kind])

  const remainingMs = Math.max(0, deadline - now)

  useEffect(() => {
    if (phase.kind === 'playing' && deadline > 0 && remainingMs === 0 && !submitting) {
      setPhase({ kind: 'expired' })
    }
  }, [phase.kind, deadline, remainingMs, submitting])

  // show the result, then move on by itself
  const finishedKind = phase.kind === 'solved' || phase.kind === 'expired' ? phase.kind : null
  const solvedPoints = phase.kind === 'solved' ? phase.points : 0
  useEffect(() => {
    if (!finishedKind) return
    const ms = finishedKind === 'solved' ? resultHoldSolvedMs(solvedPoints) : RESULT_HOLD_EXPIRED_MS
    setHoldMs(ms)
    const t = setTimeout(onFinished, ms)
    return () => clearTimeout(t)
  }, [finishedKind, solvedPoints, onFinished])

  const onPick = useCallback(
    async (r: SearchResult) => {
      if (submitting) return
      setSubmitting(true)
      setFlash(null)
      try {
        const g = await api.guess(question.id, r.mediaType, r.tmdbId)
        syncClock(g.serverTime)
        switch (g.result) {
          case 'CORRECT':
            setGuesses((list) => [...list, { key: resultKey(r), title: r.title, correct: true }])
            setPhase({ kind: 'solved', points: g.points ?? 0, sharePercent: g.sharePercent })
            break
          case 'WRONG':
            setGuesses((list) => [...list, { key: resultKey(r), title: r.title, correct: false }])
            setDeadline(Date.parse(g.deadlineAt!))
            setFlash(g.bonusesUsed !== bonusesUsed ? 'Wrong · +2 s' : 'Wrong')
            setBonusesUsed(g.bonusesUsed ?? 0)
            break
          case 'DUPLICATE_GUESS':
            setFlash('Already guessed')
            break
          case 'EXPIRED':
            setPhase({ kind: 'expired' })
            break
          case 'ALREADY_SOLVED':
            setPhase({ kind: 'solved', points: g.points ?? 0 })
            break
        }
      } catch (e) {
        setFlash(e instanceof ApiError ? e.message : 'Guess failed')
      } finally {
        setSubmitting(false)
      }
    },
    [question.id, submitting, bonusesUsed],
  )

  const guessed = new Set(guesses.map((g) => g.key))
  const seconds = Math.ceil(remainingMs / 1000)
  const fraction = Math.min(1, remainingMs / (BASE_SECONDS * 1000))

  return (
    <section className="question">
      <div className="question-top">
        <span className="muted">
          Question {question.position} of {total} · {question.acceptedType}
        </span>
        <span className="progress-dots" aria-hidden="true">
          {Array.from({ length: total }, (_, i) => (
            <span key={i} className={i + 1 < question.position ? 'done' : i + 1 === question.position ? 'now' : ''} />
          ))}
        </span>
      </div>

      <h2 className="question-text">{question.text}</h2>

      {phase.kind === 'loading' && <p className="muted">Starting…</p>}
      {phase.kind === 'error' && (
        <div className="result expired">
          <p className="error">{phase.message}</p>
          <button className="primary" onClick={onFinished}>
            Try again
          </button>
        </div>
      )}

      {phase.kind === 'playing' && (
        <>
          <div className={`timer${seconds <= 5 ? ' urgent' : ''}`}>
            <div className="timer-bar" style={{ transform: `scaleX(${fraction})` }} />
            <span className="timer-text">{seconds}s</span>
          </div>
          <p className="muted small">Wrong guesses add 2 s ({maxBonuses - bonusesUsed} left)</p>
          <SearchBox type={question.acceptedType} disabled={submitting} guessed={guessed} onPick={onPick} />
          {flash && <p className="flash">{flash}</p>}
        </>
      )}

      {phase.kind === 'solved' && <AwardDrop points={phase.points} sharePercent={phase.sharePercent} />}

      {phase.kind === 'expired' && (
        <div className="result expired">
          <div className="result-points">0</div>
          <div>Time's up.</div>
        </div>
      )}

      {guesses.length > 0 && (
        <ul className="guesses">
          {guesses.map((g) => (
            <li key={g.key} className={g.correct ? 'ok' : 'bad'}>
              {g.correct ? '✓' : '✗'} {g.title}
            </li>
          ))}
        </ul>
      )}

      {finishedKind && holdMs !== null && (
        <div className="up-next">
          <span className="muted small">{question.position === total ? 'Final results…' : 'Next question…'}</span>
          <div className="up-next-bar" style={{ animationDuration: `${holdMs}ms` }} />
        </div>
      )}
    </section>
  )
}
