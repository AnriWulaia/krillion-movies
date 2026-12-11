import type { ReactNode } from 'react'
import type { Tier, TierId } from '../game/tiers'
import { starPoints } from './Statuette'

/** A scalloped seal, like the foil sticker on an award envelope. */
function sealPath(cx: number, cy: number, outer: number, inner: number, bumps: number): string {
  let d = ''
  for (let i = 0; i <= bumps * 2; i++) {
    const r = i % 2 === 0 ? outer : inner
    const a = (i * Math.PI) / bumps
    const x = cx + r * Math.cos(a)
    const y = cy + r * Math.sin(a)
    d += `${i === 0 ? 'M' : 'L'}${x.toFixed(2)} ${y.toFixed(2)} `
  }
  return d + 'Z'
}

/** Leaves along both sides of a wreath. */
function laurel(color: string): ReactNode {
  const leaves: ReactNode[] = []
  for (const side of [-1, 1]) {
    for (let i = 0; i < 7; i++) {
      const a = ((112 + i * 20) * Math.PI) / 180
      const x = 60 + side * -Math.cos(a) * 40
      const y = 62 + Math.sin(a) * -40 + 6
      const rot = side * (i * 20 - 30) + (side === 1 ? 0 : 180)
      leaves.push(
        <ellipse key={`${side}-${i}`} cx={x} cy={y} rx="6.4" ry="2.6" fill={color} opacity={0.9 - i * 0.05}
          transform={`rotate(${rot} ${x} ${y})`} />,
      )
    }
  }
  return leaves
}

const EMBLEMS: Record<TierId, (c: string) => ReactNode> = {
  // a strip of film, snipped in two
  cut: (c) => (
    <g fill="none" stroke={c} strokeWidth="2.4">
      <g transform="rotate(-18 44 60)">
        <rect x="24" y="50" width="34" height="22" rx="2" />
        <path d="M28 54h4M36 54h4M44 54h4M52 54h4M28 68h4M36 68h4M44 68h4M52 68h4" />
      </g>
      <g transform="rotate(-18 78 60) translate(4 6)">
        <rect x="64" y="50" width="30" height="22" rx="2" />
        <path d="M68 54h4M76 54h4M84 54h4M68 68h4M76 68h4M84 68h4" />
      </g>
    </g>
  ),
  // a single admission stub
  extra: (c) => (
    <g>
      <path d="M32 46h56v9a6 6 0 0 0 0 12v9H32v-9a6 6 0 0 0 0-12z" fill="none" stroke={c} strokeWidth="2.6" strokeLinejoin="round" />
      <path d="M72 48v26" stroke={c} strokeWidth="2" strokeDasharray="2 3" />
      <path d="M42 57h20M42 64h14" stroke={c} strokeWidth="2.4" strokeLinecap="round" />
    </g>
  ),
  // two stars: billed alongside someone
  supporting: (c) => (
    <g fill={c}>
      <polygon points={starPoints(46, 62, 14, 6)} />
      <polygon points={starPoints(76, 58, 11, 4.8)} opacity="0.75" />
    </g>
  ),
  // one star in its own spotlight
  lead: (c) => (
    <g>
      <g stroke={c} strokeWidth="2.4" strokeLinecap="round" opacity="0.7">
        {Array.from({ length: 8 }, (_, i) => {
          const a = (i * Math.PI) / 4 - Math.PI / 2
          return <line key={i} x1={60 + Math.cos(a) * 27} y1={61 + Math.sin(a) * 27} x2={60 + Math.cos(a) * 33} y2={61 + Math.sin(a) * 33} />
        })}
      </g>
      <polygon points={starPoints(60, 62, 21, 9)} fill={c} />
    </g>
  ),
  // a clapperboard
  'directors-cut': (c) => (
    <g>
      <rect x="34" y="56" width="52" height="30" rx="3" fill="none" stroke={c} strokeWidth="2.6" />
      <path d="M34 66h52" stroke={c} strokeWidth="2" />
      <g transform="rotate(-14 34 50)">
        <rect x="34" y="42" width="52" height="10" rx="2" fill={c} />
        <path d="M44 42l-6 10M56 42l-6 10M68 42l-6 10M80 42l-6 10" stroke="#060a14" strokeWidth="3.2" />
      </g>
      <path d="M44 74h20M44 80h12" stroke={c} strokeWidth="2.2" strokeLinecap="round" />
    </g>
  ),
  // the statuette itself, in a wreath
  'best-picture': (c) => (
    <g>
      {laurel(c)}
      <use href="#km-statuette" x="47" y="30" width="26" height="65" />
    </g>
  ),
}

interface Props {
  tier: Tier
  className?: string
  /** a label for screen readers; leave out when the tier name is printed next to it */
  title?: string
}

/** The tier's badge: a foil seal with the tier's emblem. */
export function TierBadge({ tier, className, title }: Props) {
  const c = tier.color
  const id = `badge-${tier.id}`
  return (
    <svg className={className} viewBox="0 0 120 120" role={title ? 'img' : undefined} aria-hidden={title ? undefined : true}
      aria-label={title} focusable="false">
      <defs>
        <radialGradient id={`${id}-bg`} cx="50%" cy="38%" r="65%">
          <stop offset="0" stopColor="#1a2640" />
          <stop offset="1" stopColor="#070c18" />
        </radialGradient>
      </defs>
      <path d={sealPath(60, 60, 57, 53, 28)} fill={c} opacity={tier.id === 'cut' ? 0.5 : 0.95} />
      <circle cx="60" cy="60" r="50" fill={`url(#${id}-bg)`} />
      <circle cx="60" cy="60" r="45" fill="none" stroke={c} strokeWidth="1.2" strokeDasharray={tier.id === 'cut' ? '3 4' : undefined} opacity="0.7" />
      {EMBLEMS[tier.id](c)}
    </svg>
  )
}
