import { useId } from 'react'

export type StatuetteMood = 'smile' | 'joy' | 'sad'

const OL = '#4a2e05'
const GOLD = '#f2b72a'
const GOLD_SHADE = '#c98a12'
const GOLD_HI = '#fff1b3'

/**
 * A chunky cartoon award statuette: a gold figure with crossed arms on a stacked black base.
 * Drawn for this game; the face changes with the mood.
 */
export function CartoonStatuette({ mood = 'smile', className }: { mood?: StatuetteMood; className?: string }) {
  const id = useId().replace(/:/g, '')
  const base = `cs-base-${id}`
  const gold = `cs-gold-${id}`
  return (
    <svg className={className} viewBox="0 0 100 230" aria-hidden="true">
      <defs>
        <linearGradient id={base} x1="0" x2="1">
          <stop offset="0" stopColor="#2a2a36" />
          <stop offset="0.35" stopColor="#14141c" />
          <stop offset="1" stopColor="#07070b" />
        </linearGradient>
        <linearGradient id={gold} x1="0" x2="1">
          <stop offset="0" stopColor="#ffd75e" />
          <stop offset="0.55" stopColor={GOLD} />
          <stop offset="1" stopColor={GOLD_SHADE} />
        </linearGradient>
      </defs>

      <g stroke={OL} strokeWidth="3" strokeLinejoin="round" strokeLinecap="round">
        {/* base */}
        <rect x="12" y="192" width="76" height="30" rx="7" fill={`url(#${base})`} />
        <rect x="20" y="170" width="60" height="25" rx="6" fill={`url(#${base})`} />
        <rect x="24" y="158" width="52" height="14" rx="6" fill={`url(#${gold})`} />

        {/* legs and robe */}
        <path d="M39 160 L36 118 Q35 106 40 102 L60 102 Q65 106 64 118 L61 160 Z" fill={`url(#${gold})`} />
        <path d="M50 112 L50 158" fill="none" strokeWidth="2" />

        {/* torso */}
        <path d="M31 64 Q50 54 69 64 Q74 82 66 106 L34 106 Q26 82 31 64 Z" fill={`url(#${gold})`} />

        {/* crossed arms: outline then fill, so the second arm sits over the first */}
        <path d="M33 68 Q30 88 40 91 L64 81" fill="none" stroke={OL} strokeWidth="13" />
        <path d="M33 68 Q30 88 40 91 L64 81" fill="none" stroke={GOLD} strokeWidth="7" />
        <path d="M67 68 Q70 90 60 93 L36 82" fill="none" stroke={OL} strokeWidth="13" />
        <path d="M67 68 Q70 90 60 93 L36 82" fill="none" stroke={GOLD} strokeWidth="7" />

        {/* neck and head */}
        <rect x="44" y="48" width="12" height="12" rx="3" fill={GOLD} />
        <ellipse cx="50" cy="36" rx="16" ry="17" fill={`url(#${gold})`} />
      </g>

      {/* shine */}
      <g fill="none" stroke={GOLD_HI} strokeLinecap="round">
        <path d="M39 27 Q41 23 45 22" strokeWidth="3" />
        <path d="M36 70 Q35 84 38 100" strokeWidth="3" opacity="0.8" />
        <path d="M40 112 L41 150" strokeWidth="2.5" opacity="0.7" />
        <path d="M28 163 L34 163" strokeWidth="2.5" opacity="0.8" />
      </g>
      <g fill="#ffffff" opacity="0.16">
        <rect x="17" y="196" width="7" height="22" rx="3.5" />
        <rect x="25" y="174" width="6" height="17" rx="3" />
      </g>

      <Face mood={mood} />
    </svg>
  )
}

function Face({ mood }: { mood: StatuetteMood }) {
  return (
    <g stroke={OL} strokeLinecap="round" fill="none">
      <circle cx="40.5" cy="42" r="3" fill="#ff8a5c" stroke="none" opacity="0.45" />
      <circle cx="59.5" cy="42" r="3" fill="#ff8a5c" stroke="none" opacity="0.45" />
      {mood === 'joy' ? (
        <>
          <path d="M41 37 Q44 32 47 37" strokeWidth="2.4" />
          <path d="M53 37 Q56 32 59 37" strokeWidth="2.4" />
          <path d="M44 43 Q50 51 56 43 Z" fill="#7a2a10" strokeWidth="2" />
        </>
      ) : mood === 'sad' ? (
        <>
          <path d="M40 31 L46 33" strokeWidth="2" />
          <path d="M60 31 L54 33" strokeWidth="2" />
          <ellipse cx="44" cy="37" rx="2.2" ry="3" fill={OL} stroke="none" />
          <ellipse cx="56" cy="37" rx="2.2" ry="3" fill={OL} stroke="none" />
          <path d="M45 47 Q50 43 55 47" strokeWidth="2.2" />
        </>
      ) : (
        <>
          <ellipse cx="44" cy="36" rx="2.4" ry="3.4" fill={OL} stroke="none" />
          <ellipse cx="56" cy="36" rx="2.4" ry="3.4" fill={OL} stroke="none" />
          <circle cx="44.8" cy="34.8" r="0.9" fill="#fff" stroke="none" />
          <circle cx="56.8" cy="34.8" r="0.9" fill="#fff" stroke="none" />
          <path d="M45 44 Q50 48.5 55 44" strokeWidth="2.2" />
        </>
      )}
    </g>
  )
}
