import { useState } from 'react'
import { tierFor } from '../game/tiers'
import { ResultView } from '../components/ResultView'

/** One score per tier, for the bar. */
const PRESETS: { score: string; label: string }[] = [
  { score: 'miss', label: 'Miss' },
  { score: '24', label: '24' },
  { score: '55', label: '55' },
  { score: '78', label: '78' },
  { score: '87', label: '87' },
  { score: '96', label: '96' },
]

/**
 * Dev only (?score=NN or ?score=miss): the result screen for any score, without playing a
 * prompt, so every tier's reveal and toss can be checked. Never built into production.
 */
export default function ScorePreview({ raw }: { raw: string }) {
  const [take, setTake] = useState(0)
  const parsed = Number(raw)
  const score = raw === 'miss' || !Number.isFinite(parsed) ? null : Math.max(10, Math.min(100, Math.round(parsed)))

  return (
    <section className="question">
      <div className="prompt-card panel">
        <p className="eyebrow">Preview · {tierFor(score).name}</p>
        <h2 className="prompt-text">Name a movie set mostly on a single night</h2>
        <p className="prompt-hint">Dev preview of the result screen · score {score ?? 'none'}</p>
      </div>
      <ResultView
        key={`${raw}-${take}`}
        score={score}
        answer={score === null ? undefined : 'Night on Earth'}
        sharePercent={score === null ? undefined : Math.max(0.5, 100 - score)}
        onNext={() => {
          window.scrollTo(0, 0)
          setTake((n) => n + 1)
        }}
      />
      <nav className="dev-bar" aria-label="Preview scores">
        {PRESETS.map((p) => (
          <a key={p.score} href={`?score=${p.score}`} className={p.score === raw ? 'on' : ''}>
            {p.label}
          </a>
        ))}
      </nav>
    </section>
  )
}
