import { useCallback, useEffect, useState } from 'react'
import { api, ApiError, serverNow, syncClock, type DailyQuestion, type SearchResult } from '../api'
import { ResultView, type GuessRow } from './ResultView'
import { SearchBox, resultKey } from './SearchBox'
import { ErrorState, LoadingState } from './States'

const BASE_SECONDS = 30
const RING_R = 24
const RING_C = 2 * Math.PI * RING_R

type Phase =
  | { kind: 'loading' }
  | { kind: 'playing' }
  | { kind: 'solved'; points: number; sharePercent?: number; answer?: string; instant: boolean }
  | { kind: 'expired'; instant: boolean }
  | { kind: 'error'; message: string }

interface Props {
  question: DailyQuestion
  total: number
  /** points from the day's earlier prompts */
  boxOffice: number
  /** to the next prompt, or the summary after the last */
  onNext: () => void
}

/** One prompt, start to finish. No way back: the only way out is forward. */
export function QuestionScreen({ question, total, boxOffice, onNext }: Props) {
  const [phase, setPhase] = useState<Phase>({ kind: 'loading' })
  const [attempt, setAttempt] = useState(0)
  const [deadline, setDeadline] = useState(0)
  const [bonusesUsed, setBonusesUsed] = useState(0)
  const [maxBonuses, setMaxBonuses] = useState(5)
  const [guesses, setGuesses] = useState<GuessRow[]>([])
  const [submitting, setSubmitting] = useState(false)
  const [flash, setFlash] = useState<{ text: string; n: number } | null>(null)
  const [now, setNow] = useState(serverNow())

  // start (or resume) the attempt
  useEffect(() => {
    let cancelled = false
    setPhase({ kind: 'loading' })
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
          setPhase({ kind: 'solved', points: s.points ?? 0, instant: true })
        } else {
          setPhase({ kind: 'expired', instant: true })
        }
      })
      .catch((e: unknown) => {
        if (!cancelled) setPhase({ kind: 'error', message: e instanceof ApiError ? e.message : 'Could not start the prompt' })
      })
    return () => {
      cancelled = true
    }
  }, [question.id, attempt])

  // tick the countdown while playing
  useEffect(() => {
    if (phase.kind !== 'playing') return
    const id = setInterval(() => setNow(serverNow()), 100)
    return () => clearInterval(id)
  }, [phase.kind])

  const remainingMs = Math.max(0, deadline - now)

  useEffect(() => {
    if (phase.kind === 'playing' && deadline > 0 && remainingMs === 0 && !submitting) {
      setPhase({ kind: 'expired', instant: false })
    }
  }, [phase.kind, deadline, remainingMs, submitting])

  const onPick = useCallback(
    async (r: SearchResult) => {
      if (submitting) return
      setSubmitting(true)
      try {
        const g = await api.guess(question.id, r.mediaType, r.tmdbId)
        if (g.serverTime) syncClock(g.serverTime)
        switch (g.result) {
          case 'CORRECT':
            setGuesses((list) => [...list, { key: resultKey(r), title: r.title, correct: true }])
            setFlash(null)
            setPhase({ kind: 'solved', points: g.points ?? 0, sharePercent: g.sharePercent, answer: r.title, instant: false })
            break
          case 'WRONG':
            setGuesses((list) => [...list, { key: resultKey(r), title: r.title, correct: false }])
            setDeadline(Date.parse(g.deadlineAt!))
            setFlash((f) => ({ text: g.bonusesUsed !== bonusesUsed ? 'Not this one · +2 s' : 'Not this one', n: (f?.n ?? 0) + 1 }))
            setBonusesUsed(g.bonusesUsed ?? 0)
            break
          case 'DUPLICATE_GUESS':
            setFlash((f) => ({ text: 'Already tried that one', n: (f?.n ?? 0) + 1 }))
            break
          case 'EXPIRED':
            setPhase({ kind: 'expired', instant: false })
            break
          case 'ALREADY_SOLVED':
            setPhase({ kind: 'solved', points: g.points ?? 0, instant: true })
            break
        }
      } catch (e) {
        setFlash((f) => ({ text: e instanceof ApiError ? e.message : 'That answer did not go through', n: (f?.n ?? 0) + 1 }))
      } finally {
        setSubmitting(false)
      }
    },
    [question.id, submitting, bonusesUsed],
  )

  const guessed = new Set(guesses.map((g) => g.key))
  const seconds = Math.ceil(remainingMs / 1000)
  const fraction = Math.min(1, remainingMs / (BASE_SECONDS * 1000))
  const urgent = seconds <= 5
  const earned = phase.kind === 'solved' ? phase.points : 0

  return (
    <section className="question" aria-labelledby="prompt-text">
      <div className="hud">
        <div>
          <div className="hud-label">
            Prompt {question.position} of {total}
          </div>
          <div className="pips" aria-hidden="true">
            {Array.from({ length: total }, (_, i) => (
              <span key={i} className={i + 1 < question.position ? 'done' : i + 1 === question.position ? 'now' : ''} />
            ))}
          </div>
        </div>
        <div style={{ textAlign: 'right' }}>
          <div className="hud-label">Box office</div>
          <div className="hud-value">{boxOffice + (phase.kind === 'solved' ? earned : 0)}</div>
        </div>
      </div>

      <div className="prompt-card panel prompt-enter">
        <p className="eyebrow">Name a {question.acceptedType === 'tv' ? 'show' : question.acceptedType}</p>
        <h2 id="prompt-text" className="prompt-text">
          {question.text}
        </h2>
        <p className="prompt-hint">The fewer people who pick it, the bigger the award</p>
      </div>

      {phase.kind === 'loading' && <LoadingState label="Threading the projector" />}
      {phase.kind === 'error' && (
        <ErrorState message={phase.message} onRetry={() => setAttempt((n) => n + 1)} />
      )}

      {phase.kind === 'playing' && (
        <>
          <div className="answer-row">
            <div className={`ring${urgent ? ' urgent' : ''}`} role="timer" aria-label={`${seconds} seconds left`}>
              <svg viewBox="0 0 56 56" aria-hidden="true">
                <circle className="ring-track" cx="28" cy="28" r={RING_R} />
                <circle className="ring-fill" cx="28" cy="28" r={RING_R} strokeDasharray={RING_C} strokeDashoffset={RING_C * (1 - fraction)} />
              </svg>
              <span className="ring-text" aria-hidden="true">
                {seconds}
              </span>
            </div>
            <SearchBox type={question.acceptedType} disabled={submitting} guessed={guessed} onPick={onPick} />
          </div>
          <div className="answer-meta small">
            <span aria-live="assertive">{flash && <span key={flash.n} className="flash">{flash.text}</span>}</span>
            <span className="muted">Wrong guesses add 2 s · {maxBonuses - bonusesUsed} left</span>
          </div>
          {guesses.length > 0 && (
            <ul className="guesses" aria-label="Tried so far">
              {guesses.map((g) => (
                <li key={g.key} className={g.correct ? 'ok' : 'bad'}>
                  {g.title}
                </li>
              ))}
            </ul>
          )}
        </>
      )}

      {phase.kind === 'solved' && (
        <ResultView
          score={phase.points}
          answer={phase.answer}
          sharePercent={phase.sharePercent}
          instant={phase.instant}
          onNext={onNext}
        />
      )}

      {phase.kind === 'expired' && (
        <ResultView
          score={null}
          instant={phase.instant}
          onNext={onNext}
        />
      )}
    </section>
  )
}
