import { act, render, screen } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { SettingsProvider } from '../game/settings'
import { RESULT_SECONDS } from '../game/tiers'
import { ResultView } from './ResultView'

function renderResult(props: Partial<Parameters<typeof ResultView>[0]> & { calm?: boolean }) {
  const { calm = true, ...rest } = props
  localStorage.setItem('km-settings', JSON.stringify({ reduceMotion: calm, grain: false }))
  const onNext = vi.fn()
  render(
    <SettingsProvider>
      <ResultView score={87} answer="Night on Earth" sharePercent={13} onNext={onNext} {...rest} />
    </SettingsProvider>,
  )
  return onNext
}

describe('ResultView', () => {
  beforeEach(() => {
    vi.useFakeTimers()
  })
  afterEach(() => {
    vi.useRealTimers()
  })

  it('shows the answer, the share of players, the points and the tier', () => {
    renderResult({})
    expect(screen.getByRole('heading', { name: '“Night on Earth”' })).toBeTruthy()
    expect(screen.getByText('13%')).toBeTruthy()
    expect(screen.getAllByText('+87').length).toBeGreaterThan(0)
    expect(screen.getAllByText("Director's Cut").length).toBeGreaterThan(0)
  })

  it('says under 1% for the rarest answers', () => {
    renderResult({ sharePercent: 0.4 })
    expect(screen.getByText('Under 1%')).toBeTruthy()
  })

  it('moves on by itself, once, after the result has had its time', () => {
    const onNext = renderResult({})
    act(() => {
      vi.advanceTimersByTime(RESULT_SECONDS * 1000 - 50)
    })
    expect(onNext).not.toHaveBeenCalled()
    act(() => {
      vi.advanceTimersByTime(100)
    })
    expect(onNext).toHaveBeenCalledTimes(1)
    act(() => {
      vi.advanceTimersByTime(10_000)
    })
    expect(onNext).toHaveBeenCalledTimes(1)
  })

  it('moves on by itself after the drop too', () => {
    const onNext = renderResult({ calm: false, score: 96 })
    act(() => {
      vi.advanceTimersByTime(1500)
    })
    expect(onNext).not.toHaveBeenCalled()
    act(() => {
      vi.advanceTimersByTime(5000)
    })
    expect(onNext).toHaveBeenCalledTimes(1)
  })

  it('shows a time-out on the cutting-room floor with no points', () => {
    renderResult({ score: null, answer: undefined, sharePercent: undefined })
    expect(screen.getByText("Time's up")).toBeTruthy()
    expect(screen.getByRole('heading', { name: 'Cutting-room floor' })).toBeTruthy()
    expect(screen.getByText('No points this time')).toBeTruthy()
  })
})
