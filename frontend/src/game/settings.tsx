import { createContext, useContext, useEffect, useMemo, useState, type ReactNode } from 'react'
import { useReducedMotion } from 'motion/react'

export interface Settings {
  /** force calm mode even when the system allows motion */
  reduceMotion: boolean
  grain: boolean
}

const KEY = 'km-settings'
const DEFAULTS: Settings = { reduceMotion: false, grain: true }

function load(): Settings {
  try {
    return { ...DEFAULTS, ...(JSON.parse(localStorage.getItem(KEY) ?? '{}') as Partial<Settings>) }
  } catch {
    return DEFAULTS
  }
}

interface Ctx {
  settings: Settings
  update: (patch: Partial<Settings>) => void
  /** true when either the system or the player asked for less motion */
  calm: boolean
}

const SettingsContext = createContext<Ctx | null>(null)

export function SettingsProvider({ children }: { children: ReactNode }) {
  const [settings, setSettings] = useState<Settings>(load)
  const systemReduced = useReducedMotion() ?? false
  const calm = systemReduced || settings.reduceMotion

  useEffect(() => {
    localStorage.setItem(KEY, JSON.stringify(settings))
    document.documentElement.dataset.grain = settings.grain ? 'on' : 'off'
    document.documentElement.dataset.motion = settings.reduceMotion ? 'reduced' : 'full'
  }, [settings])

  const value = useMemo<Ctx>(
    () => ({ settings, calm, update: (patch) => setSettings((s) => ({ ...s, ...patch })) }),
    [settings, calm],
  )
  return <SettingsContext.Provider value={value}>{children}</SettingsContext.Provider>
}

export function useSettings(): Ctx {
  const ctx = useContext(SettingsContext)
  if (!ctx) throw new Error('useSettings outside SettingsProvider')
  return ctx
}
