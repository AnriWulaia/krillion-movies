import type { CSSProperties } from 'react'

/** Points run from 10 (everyone picked it) to 100 (nobody did). */
const MIN_POINTS = 10
const MAX_POINTS = 100
/** 7 questions × 100 points: the bottom of the reel. */
export const MAX_DAILY_POINTS = 700

/** A gold statuette: a figure with a star, on a stepped base. Our own drawing. */
export function Statuette({ size = 64, className = '' }: { size?: number; className?: string }) {
  return (
    <svg className={`statuette ${className}`} width={size * 0.42} height={size} viewBox="0 0 42 100" aria-hidden="true">
      <defs>
        <linearGradient id="gold" x1="0" x2="1">
          <stop offset="0" stopColor="#8a6a12" />
          <stop offset="0.35" stopColor="#ffe48a" />
          <stop offset="0.6" stopColor="#e8b830" />
          <stop offset="1" stopColor="#7a5a0c" />
        </linearGradient>
      </defs>
      {/* star */}
      <path d="M21 2 l2.4 5 5.4.6-4 3.7 1.1 5.3L21 14l-4.9 2.6 1.1-5.3-4-3.7 5.4-.6z" fill="url(#gold)" />
      {/* head */}
      <circle cx="21" cy="22" r="4.6" fill="url(#gold)" />
      {/* body: shoulders, arms raised to the chest, long tapered legs */}
      <path
        d="M14 29 q7-3 14 0 l1.5 9 -3.5 3 -1 22 -2 10 h-4 l-2-10 -1-22 -3.5-3z"
        fill="url(#gold)"
      />
      {/* base */}
      <rect x="12" y="73" width="18" height="5" rx="1" fill="url(#gold)" />
      <rect x="8" y="78" width="26" height="9" rx="1.5" fill="#1a1612" stroke="url(#gold)" strokeWidth="1.5" />
      <rect x="5" y="87" width="32" height="10" rx="2" fill="#1a1612" stroke="url(#gold)" strokeWidth="1.5" />
    </svg>
  )
}

export function rarityLabel(points: number): string {
  if (points >= 85) return 'Deep cut'
  if (points >= 65) return 'Rare find'
  if (points >= 35) return 'Good call'
  return 'Crowd favourite'
}

/**
 * The result of a correct answer: the statuette drops down a shaft. A common answer
 * barely moves; the rarer the answer, the further (and longer) it falls.
 */
export function AwardDrop({ points, sharePercent }: { points: number; sharePercent?: number }) {
  const depth = Math.min(1, Math.max(0, (points - MIN_POINTS) / (MAX_POINTS - MIN_POINTS)))
  const style = {
    '--drop': `${Math.round(depth * 170)}px`,
    '--dur': `${(0.45 + depth * 0.95).toFixed(2)}s`,
  } as CSSProperties

  return (
    <div className={`award-drop${depth >= 0.83 ? ' deep' : ''}`} style={style}>
      <div className="shaft" aria-hidden="true">
        <span className="shaft-label top">common</span>
        <span className="shaft-label bottom">rare</span>
        <div className="drop-figure">
          <Statuette size={70} />
          <span className="sparkle" />
        </div>
      </div>
      <div className="award-text">
        <div className="award-points">+{points}</div>
        <div className="award-tier">{rarityLabel(points)}</div>
        {sharePercent !== undefined && (
          <div className="muted small">About {sharePercent}% of players picked this answer.</div>
        )}
      </div>
    </div>
  )
}

/** The day's total as a film reel the statuette has fallen down: 700 points is the bottom. */
export function ReelMeter({ total }: { total: number }) {
  const depth = Math.min(1, total / MAX_DAILY_POINTS)
  return (
    <div className="reel" title={`${total} of ${MAX_DAILY_POINTS} points`}>
      <div className="reel-strip" aria-hidden="true" />
      <div className="reel-figure" style={{ top: `calc(${depth} * (100% - 44px))` }}>
        <Statuette size={44} />
      </div>
    </div>
  )
}
