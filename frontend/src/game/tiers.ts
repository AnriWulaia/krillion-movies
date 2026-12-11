/**
 * Score → tier → how deep the statuette sinks, all in one place.
 *
 * The score is the points the server gives a correct answer (10 to 100, see ScoringService):
 * round(100 × (1 − share)), where share is how many players picked that answer. A wrong
 * answer or a time-out has no score (null) and lands on the cutting-room floor.
 *
 * To retune the game's feel, edit only this file: the ranges, names and lines, the colours,
 * the drop, and how long the result stays up.
 */

export type TierId = 'cut' | 'extra' | 'supporting' | 'lead' | 'directors-cut' | 'best-picture'

export interface Tier {
  id: TierId
  name: string
  /** lowest score in this tier (inclusive); the next tier's min ends it */
  min: number
  /** the one-line verdict under the result */
  line: string
  /** badge and accent colour */
  color: string
  /** gold stars that burst out when the statuette lands */
  stars: number
}

/**
 * The drop. After a correct answer the statuette is tossed up from the 0 line, then sinks down a
 * ruler of points and lands on the mark it earned: the rarer the answer, the deeper it goes.
 */
export const DROP = {
  /** ruler length: px per point (100 points = 100 × this) */
  pxPerPoint: 14,
  /** how high the toss goes before the fall, from score 10 to 100, in px */
  hopPx: [30, 90] as [number, number],
  /** seconds going up */
  hopSeconds: 0.34,
  /** seconds sinking to the mark, from score 10 to 100 */
  fallSeconds: [0.55, 1.6] as [number, number],
  /** whole flips on the way down, from score 10 to 100 */
  spins: [0, 2] as [number, number],
  /** seconds the result stays up after the landing, before the next prompt rolls in by itself */
  holdSeconds: 1.6,
}

/** How long a result with no drop (time's up, calm mode) stays on screen. */
export const RESULT_SECONDS = 3

export const MISS: Tier = {
  id: 'cut',
  name: 'Cutting-room floor',
  min: 0,
  line: "Didn't make the final edit.",
  color: '#8a97b1',
  stars: 0,
}

/** Lowest first. */
export const TIERS: Tier[] = [
  { id: 'extra', name: 'Extra', min: 0, line: 'Half the audience said it too.', color: '#a9b4c8', stars: 0 },
  { id: 'supporting', name: 'Supporting', min: 40, line: 'A solid pick with some company.', color: '#d39a68', stars: 4 },
  { id: 'lead', name: 'Lead', min: 70, line: 'Few people went there. You did.', color: '#e9b949', stars: 6 },
  { id: 'directors-cut', name: "Director's Cut", min: 85, line: 'The version only the fans know.', color: '#f0c860', stars: 8 },
  { id: 'best-picture', name: 'Best Picture', min: 90, line: 'One in a krillion. The room stands up.', color: '#f8dc8c', stars: 12 },
]

/** The tier for a score; null (wrong or out of time) is the cutting-room floor. */
export function tierFor(score: number | null | undefined): Tier {
  if (score == null) return MISS
  let found = TIERS[0]
  for (const t of TIERS) if (score >= t.min) found = t
  return found
}
