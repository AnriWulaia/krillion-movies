import { describe, expect, it } from 'vitest'
import { DROP, MISS, RESULT_SECONDS, TIERS, tierFor } from './tiers'

describe('tierFor', () => {
  it('puts a wrong answer or a time-out on the cutting-room floor', () => {
    expect(tierFor(null)).toBe(MISS)
    expect(tierFor(undefined)).toBe(MISS)
  })

  it.each([
    [10, 'extra'],
    [39, 'extra'],
    [40, 'supporting'],
    [69, 'supporting'],
    [70, 'lead'],
    [84, 'lead'],
    [85, 'directors-cut'],
    [89, 'directors-cut'],
    [90, 'best-picture'],
    [100, 'best-picture'],
  ])('score %i is %s', (score, id) => {
    expect(tierFor(score).id).toBe(id)
  })

  it('lists the tiers lowest first, starting at 0', () => {
    expect(TIERS[0].min).toBe(0)
    const mins = TIERS.map((t) => t.min)
    expect([...mins].sort((a, b) => a - b)).toEqual(mins)
  })

  it('gives rarer tiers at least as many landing stars', () => {
    const stars = TIERS.map((t) => t.stars)
    expect([...stars].sort((a, b) => a - b)).toEqual(stars)
  })
})

describe('the drop settings', () => {
  it('keep ranges in order and the result on screen for a sensible time', () => {
    expect(DROP.hopPx[0]).toBeLessThanOrEqual(DROP.hopPx[1])
    expect(DROP.fallSeconds[0]).toBeLessThanOrEqual(DROP.fallSeconds[1])
    expect(DROP.spins[0]).toBeLessThanOrEqual(DROP.spins[1])
    const longest = 0.14 + DROP.hopSeconds + DROP.fallSeconds[1] + 0.36 + DROP.holdSeconds
    expect(longest).toBeLessThan(6)
    expect(RESULT_SECONDS).toBeGreaterThanOrEqual(2)
  })
})
