/**
 * The award: an original stylised figure in a long robe, holding a star above its head with
 * both arms, on a stepped plinth. Drawn once as an SVG <symbol> and reused with <use>, so a
 * screen full of falling statuettes costs one shape.
 */

/** Points of a five-pointed star around (cx, cy). */
export function starPoints(cx: number, cy: number, outer: number, inner: number): string {
  const pts: string[] = []
  for (let i = 0; i < 10; i++) {
    const r = i % 2 === 0 ? outer : inner
    const a = -Math.PI / 2 + (i * Math.PI) / 5
    pts.push(`${(cx + r * Math.cos(a)).toFixed(2)},${(cy + r * Math.sin(a)).toFixed(2)}`)
  }
  return pts.join(' ')
}

/** Mount once near the root: the gradients and the statuette symbol every <Statuette> uses. */
export function StatuetteDefs() {
  return (
    <svg width="0" height="0" style={{ position: 'absolute' }} aria-hidden="true" focusable="false">
      <defs>
        <linearGradient id="km-gold" x1="0" x2="1" y1="0" y2="0">
          <stop offset="0" stopColor="#6e4c10" />
          <stop offset="0.28" stopColor="#d9a73a" />
          <stop offset="0.46" stopColor="#fff0b8" />
          <stop offset="0.62" stopColor="#e9b949" />
          <stop offset="1" stopColor="#7d5714" />
        </linearGradient>
        <linearGradient id="km-gold-hi" x1="0" x2="1" y1="0" y2="1">
          <stop offset="0" stopColor="#fffbe6" />
          <stop offset="0.5" stopColor="#ffe9a3" />
          <stop offset="1" stopColor="#f3c65a" />
        </linearGradient>
        <linearGradient id="km-plinth" x1="0" x2="0" y1="0" y2="1">
          <stop offset="0" stopColor="#3a2c14" />
          <stop offset="1" stopColor="#15100a" />
        </linearGradient>
        <symbol id="km-figure" viewBox="0 0 40 100">
          <polygon points={starPoints(20, 7.5, 6.5, 2.7)} />
          {/* arms raised in a V up to the star */}
          <path d="M14.6 31 L16.3 12.6 L18.1 12.9 L17.7 31 Z" />
          <path d="M25.4 31 L23.7 12.6 L21.9 12.9 L22.3 31 Z" />
          <circle cx="20" cy="22.5" r="4" />
          {/* a long robe, narrowing to the feet */}
          <path d="M14.8 28.2 Q20 25.8 25.2 28.2 L23.6 50 Q24.8 65 23.2 80.5 L16.8 80.5 Q15.2 65 16.4 50 Z" />
        </symbol>
        <symbol id="km-statuette" viewBox="0 0 40 100">
          <use href="#km-figure" fill="url(#km-gold)" />
          <rect x="10.5" y="80" width="19" height="5" rx="1" fill="url(#km-gold)" />
          <rect x="7" y="85" width="26" height="13.5" rx="1.6" fill="url(#km-plinth)" />
          <rect x="7" y="88" width="26" height="1.2" fill="#e9b94988" />
        </symbol>
        <symbol id="km-statuette-hi" viewBox="0 0 40 100">
          <use href="#km-figure" fill="url(#km-gold-hi)" />
          <rect x="10.5" y="80" width="19" height="5" rx="1" fill="url(#km-gold-hi)" />
        </symbol>
      </defs>
    </svg>
  )
}

export function Statuette({ className, highlight = false }: { className?: string; highlight?: boolean }) {
  return (
    <svg className={className} viewBox="0 0 40 100" aria-hidden="true" focusable="false">
      <use href={highlight ? '#km-statuette-hi' : '#km-statuette'} />
    </svg>
  )
}
