import { useEffect } from 'react'
import { useSettings } from '../game/settings'

const KEY = 'km-intro-seen'
const LENGTH_MS = 2500

/** Whether today's curtain still has to open (once per day per browser). */
export function introDue(date: string): boolean {
  try {
    return localStorage.getItem(KEY) !== date
  } catch {
    return false
  }
}

/**
 * The first visit of the day: the house lights up behind the wordmark and the curtain parts.
 * Click, tap or any key skips it; with reduced motion it never plays.
 */
export function CurtainIntro({ date, onDone }: { date: string; onDone: () => void }) {
  const { calm } = useSettings()

  useEffect(() => {
    try {
      localStorage.setItem(KEY, date)
    } catch {
      // private mode: the curtain just plays again next time
    }
    if (calm) {
      onDone()
      return
    }
    const t = setTimeout(onDone, LENGTH_MS)
    const skip = () => onDone()
    window.addEventListener('keydown', skip)
    return () => {
      clearTimeout(t)
      window.removeEventListener('keydown', skip)
    }
  }, [date, calm, onDone])

  if (calm) return null
  return (
    <div className="curtain" onClick={onDone} aria-hidden="true">
      <div className="curtain-valance" />
      <div className="curtain-half left" />
      <div className="curtain-half right" />
      <div className="curtain-title">
        <div className="wordmark-name">Krillion</div>
        <div className="wordmark-sub" style={{ display: 'block' }}>
          Movies · tonight's premiere
        </div>
      </div>
    </div>
  )
}
