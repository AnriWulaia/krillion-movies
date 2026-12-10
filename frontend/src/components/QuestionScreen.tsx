import { useCallback, useEffect, useState } from 'react'
import { api, ApiError, serverNow, syncClock, type DailyQuestion, type SearchResult } from '../api'
import { AwardDrop } from './Award'
import { SearchBox, resultKey } from './SearchBox'

/** The server forgives 1 s of network delay; wait a bit longer before offering the next question. */
const NEXT_AFTER_EXPIRY_MS = 1200
const BASE_SECONDS = 30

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
  isLast: boolean
  onNext: () => void
  onBack: () => void
}

export function QuestionScreen({ question, isLast, onNext, onBack }: Props) {
  const [phase, setPhase] = useState<Phase>({ kind: 'loading' })
  const [deadline, setDeadline] = useState(0)
  const [bonusesUsed, setBonusesUsed] = useState(0)
  const [maxBonuses, setMaxBonuses] = useState(5)
  const [guesses, setGuesses] = useState<GuessRow[]>([])
  const [submitting, setSubmitting] = useState(false)
  const [flash, setFlash] = useState<string | null>(null)
  const [now, setNow] = useState(serverNow())
  const [nextReady, setNextReady] = useState(false)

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

  // after time runs out, let the server's grace period pass before allowing the next question
  useEffect(() => {
    if (phase.kind === 'solved') {
      setNextReady(true)
      return
    }
    if (phase.kind !== 'expired') return
    const t = setTimeout(() => setNextReady(true), NEXT_AFTER_EXPIRY_MS)
    return () => clearTimeout(t)
  }, [phase.kind])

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
            setBonusesUsed(g.bonusesUsed ?? 0)
            setFlash(g.bonusesUsed !== bonusesUsed ? 'Wrong · +2 s' : 'Wrong')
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
        <button className="link" onClick={onBack}>
          ← All questions
        </button>
        <span className="muted">
          Question {question.position} of 7 · {question.acceptedType}
        </span>
      </div>

      <h2 className="question-text">{question.text}</h2>

      {phase.kind === 'loading' && <p className="muted">Starting…</p>}
      {phase.kind === 'error' && <p className="error">{phase.message}</p>}

      {phase.kind === 'playing' && (
        <>
          <div className={`timer${seconds <= 5 ? ' urgent' : ''}`}>
            <div className="timer-bar" style={{ transform: `scaleX(${fraction})` }} />
            <span className="timer-text">{seconds}s</span>
          </div>
          <p className="muted small">
            Wrong guesses add 2 s ({maxBonuses - bonusesUsed} left)
          </p>
          <SearchBox type={question.acceptedType} disabled={submitting} guessed={guessed} onPick={onPick} />
          {flash && <p className="flash">{flash}</p>}
        </>
      )}

      {phase.kind === 'solved' && (
        <AwardDrop points={phase.points} sharePercent={phase.sharePercent} />
      )}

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

      {(phase.kind === 'solved' || phase.kind === 'expired') && (
        <button className="primary" disabled={!nextReady} onClick={isLast ? onBack : onNext}>
          {isLast ? 'See results' : 'Next question →'}
        </button>
      )}
    </section>
  )
}
