import { useEffect, useLayoutEffect, useMemo, useRef, useState, type CSSProperties } from 'react'
import { motion, useAnimate, useMotionValue, useTransform } from 'motion/react'
import { DROP, RESULT_SECONDS, TIERS, tierFor } from '../game/tiers'
import { useSettings } from '../game/settings'
import { CartoonStatuette } from './CartoonStatuette'

export interface GuessRow {
  key: string
  title: string
  correct: boolean
}

interface Props {
  /** points for a correct answer; null for time's up */
  score: number | null
  answer?: string
  sharePercent?: number
  /** no drop (a result shown again after a reload) */
  instant?: boolean
  /** called once, when the result has had its time: to the next prompt or the summary */
  onNext: () => void
}

/** where the 0 line sits in the ruler, with room above it for the statuette and its toss */
const TOP = 150
/** drawn height of the statuette; its base stands on the line */
const STAT_H = 129
/** the camera keeps the statuette this far down the window while it sinks */
const FOLLOW = 0.62

/**
 * The result: the statuette is tossed up off the 0 line, then sinks down a ruler of points and
 * lands on the mark the answer earned, so the rarer the answer the deeper it goes. The window
 * follows it down. Then the next prompt rolls in by itself.
 */
export function ResultView({ score, answer, sharePercent, instant = false, onNext }: Props) {
  const { calm } = useSettings()
  const tier = tierFor(score)
  const drop = score !== null && !instant && !calm
  const target = TOP + (score ?? 0) * DROP.pxPerPoint
  const trackH = TOP + 100 * DROP.pxPerPoint + 60

  const [scope, animate] = useAnimate<HTMLDivElement>()
  const [windowH, setWindowH] = useState(440)
  const [landed, setLanded] = useState(!drop)
  const y = useMotionValue(drop ? TOP : target)

  useLayoutEffect(() => {
    if (scope.current) setWindowH(scope.current.clientHeight)
  }, [scope])

  const camOf = (v: number) => Math.min(Math.max(0, v - windowH * FOLLOW), trackH - windowH)
  const trackY = useTransform(y, (v) => -camOf(v))
  // +6: the drawing's base ends a little above the bottom of its box
  const flyY = useTransform(y, (v) => v - camOf(v) - STAT_H + 6)
  const points = useTransform(y, (v) => Math.min(score ?? 0, Math.max(0, Math.round((v - TOP) / DROP.pxPerPoint))))

  // the drop, and when it ends, the hold before moving on
  const totalRef = useRef(0)
  useEffect(() => {
    if (!drop) {
      y.set(target)
      return
    }
    const r = Math.min(1, Math.max(0, ((score ?? 10) - 10) / 90))
    const lerp = ([a, b]: [number, number]) => a + (b - a) * r
    const hop = lerp(DROP.hopPx)
    const up = DROP.hopSeconds
    const fall = DROP.fallSeconds[0] + (DROP.fallSeconds[1] - DROP.fallSeconds[0]) * Math.sqrt(r)
    const spins = Math.round(lerp(DROP.spins))
    const wind = 0.14
    const settle = 0.36
    const total = wind + up + fall + settle
    totalRef.current = total
    const a = wind / total
    const b = (wind + up) / total
    const c = (wind + up + fall) / total
    const d = c + 0.13 / total
    const bounce = 10 + r * 10

    y.set(TOP)
    const runs = [
      animate(y, [TOP, TOP, TOP - hop, target, target - bounce, target], {
        duration: total,
        times: [0, a, b, c, d, 1],
        ease: ['linear', 'circOut', [0.45, 0, 0.85, 0.6], 'easeOut', 'easeIn'],
      }),
      animate('.drop-spin', { rotate: [0, 0, spins * 360 + (spins ? 0 : 10), spins * 360] }, { duration: total, times: [0, a, c, 1], ease: ['linear', 'easeInOut', 'easeOut'] }),
      animate(
        '.drop-squash',
        { scaleY: [1, 0.8, 1.1, 1, 0.7, 1.06, 1], scaleX: [1, 1.15, 0.92, 1, 1.25, 0.97, 1] },
        { duration: total, times: [0, a, a + 0.04, b, c, d, 1] },
      ),
    ]
    const t = setTimeout(() => setLanded(true), c * total * 1000)
    return () => {
      clearTimeout(t)
      runs.forEach((x) => x.stop())
    }
  }, [drop, score, target, y, animate])

  // move on by itself; the latest onNext, called once
  const nextRef = useRef(onNext)
  nextRef.current = onNext
  useEffect(() => {
    const ms = drop ? (totalRef.current + DROP.holdSeconds) * 1000 : RESULT_SECONDS * 1000
    const t = setTimeout(() => nextRef.current(), ms)
    return () => clearTimeout(t)
  }, [drop])

  const marks = useMemo(() => Array.from({ length: 11 }, (_, i) => i * 10), [])
  const tierLines = TIERS.filter((t) => t.min > 0)
  const stars = useMemo(
    () => Array.from({ length: tier.stars }, (_, i) => ({ angle: (360 / tier.stars) * i + 12, dist: 50 + (i % 3) * 18 })),
    [tier.stars],
  )
  const mood = score === null ? 'sad' : landed && score >= 70 ? 'joy' : 'smile'

  return (
    <article className="result-card panel result-enter" role="status" aria-live="polite">
      {score === null ? (
        <>
          <p className="eyebrow">Time's up</p>
          <h2 className="result-tier" style={{ color: tier.color }}>
            {tier.name}
          </h2>
        </>
      ) : (
        <>
          <p className="eyebrow">Your answer</p>
          {answer && <h2 className="result-answer">“{answer}”</h2>}
          {sharePercent !== undefined && (
            <p className="result-share">
              <strong>{formatShare(sharePercent)}</strong> of players picked it
            </p>
          )}
        </>
      )}
      <div ref={scope} className="drop-shaft" aria-hidden="true">
        <div className="drop-window">
          <motion.div className="drop-track" style={{ height: trackH, y: trackY }}>
            {marks.map((p) => (
              <div key={p} className="drop-mark" style={{ top: TOP + p * DROP.pxPerPoint }}>
                <span className="drop-num">{p}</span>
              </div>
            ))}
            {tierLines.map((t) => (
              <div key={t.id} className="drop-tier" style={{ top: TOP + t.min * DROP.pxPerPoint, color: t.color }}>
                <span>{t.name}</span>
              </div>
            ))}
            {score !== null && landed && (
              <div className="drop-landing" style={{ top: target, color: tier.color }}>
                <span>+{score}</span>
              </div>
            )}
          </motion.div>
        </div>

        <motion.div className="drop-fly" style={{ y: flyY }}>
          {landed && !calm && stars.length > 0 && (
            <div className="drop-burst">
              {stars.map((s, i) => (
                <span key={i} style={{ '--a': `${s.angle}deg`, '--d': `${s.dist}px` } as CSSProperties} />
              ))}
            </div>
          )}
          <div className="drop-spin">
            <div className={`drop-squash${score === null ? ' fallen' : ''}`}>
              <CartoonStatuette mood={mood} className="drop-statuette" />
            </div>
          </div>
          {score !== null && (
            <span className="drop-pill">
              +{landed ? score : <motion.span>{points}</motion.span>}
            </span>
          )}
        </motion.div>
      </div>

      <p className="result-points">
        {score === null ? (
          'No points this time'
        ) : (
          <>
            <strong>+{score}</strong> points · <span style={{ color: tier.color }}>{tier.name}</span>
          </>
        )}
      </p>
    </article>
  )
}

function formatShare(p: number): string {
  if (p < 1) return 'Under 1%'
  return `${Math.round(p)}%`
}
