import { useEffect, useRef, useState, type ReactNode } from 'react'
import type { User } from '../api'
import { useSettings } from '../game/settings'

export type Destination = 'today' | 'leaderboard' | 'history'

const icon = (children: ReactNode) => (
  <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
    {children}
  </svg>
)

const ICONS = {
  daily: icon(<><rect x="3" y="5" width="18" height="15" rx="2" /><path d="M3 9h18M8 3v4M16 3v4M12 13l1.2 2.4 2.6.4-1.9 1.8.5 2.6-2.4-1.3-2.4 1.3.5-2.6-1.9-1.8 2.6-.4z" /></>),
  board: icon(<><path d="M8 21h8M12 17v4M7 4h10v5a5 5 0 0 1-10 0z" /><path d="M7 6H4a3 3 0 0 0 3 4M17 6h3a3 3 0 0 1-3 4" /></>),
  stats: icon(<><path d="M4 20V10M10 20V4M16 20v-7M22 20H2" /></>),
  unlimited: icon(<path d="M7 9a3 3 0 1 0 0 6c3 0 7-6 10-6a3 3 0 1 1 0 6c-3 0-7-6-10-6z" />),
  archive: icon(<><circle cx="12" cy="12" r="9" /><circle cx="12" cy="12" r="2" /><circle cx="12" cy="6.5" r="1.6" /><circle cx="12" cy="17.5" r="1.6" /><circle cx="6.5" cy="12" r="1.6" /><circle cx="17.5" cy="12" r="1.6" /></>),
  packs: icon(<><rect x="3" y="7" width="14" height="13" rx="2" /><path d="M7 4h12a2 2 0 0 1 2 2v11" /></>),
  friends: icon(<><circle cx="9" cy="8" r="3.5" /><path d="M2.5 20a6.5 6.5 0 0 1 13 0" /><path d="M16 4.5a3.5 3.5 0 0 1 0 7M18 14a6.5 6.5 0 0 1 3.5 6" /></>),
  settings: icon(<><circle cx="12" cy="12" r="3" /><path d="M12 2v3M12 19v3M2 12h3M19 12h3M4.9 4.9 7 7M17 17l2.1 2.1M4.9 19.1 7 17M17 7l2.1-2.1" /></>),
  faq: icon(<><circle cx="12" cy="12" r="9" /><path d="M9.5 9a2.5 2.5 0 1 1 3.5 2.3c-.6.3-1 .9-1 1.6V14M12 17.5v.01" /></>),
  close: icon(<path d="M6 6l12 12M18 6 6 18" />),
  back: icon(<path d="M15 6l-6 6 6 6" />),
}

interface Props {
  current: Destination
  user: User | null
  onGo: (to: Destination) => void
  onSignIn: () => void
  onSignOut: () => void
  onClose: () => void
}

type Page = 'main' | 'settings' | 'faq'

/** The menu: a panel of tiles over the dimmed house. Escape or a click outside closes it. */
export function MenuPanel({ current, user, onGo, onSignIn, onSignOut, onClose }: Props) {
  const [page, setPage] = useState<Page>('main')
  const panelRef = useRef<HTMLDivElement>(null)

  useEffect(() => {
    panelRef.current?.querySelector<HTMLElement>('button')?.focus()
  }, [page])

  useEffect(() => {
    function onKey(e: KeyboardEvent) {
      if (e.key === 'Escape') {
        if (page === 'main') onClose()
        else setPage('main')
      }
      // keep Tab inside the panel
      if (e.key === 'Tab' && panelRef.current) {
        const items = panelRef.current.querySelectorAll<HTMLElement>('button:not(:disabled), [href]')
        const first = items[0]
        const last = items[items.length - 1]
        if (e.shiftKey && document.activeElement === first) {
          e.preventDefault()
          last.focus()
        } else if (!e.shiftKey && document.activeElement === last) {
          e.preventDefault()
          first.focus()
        }
      }
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [page, onClose])

  const titles: Record<Page, string> = { main: 'Menu', settings: 'Settings', faq: 'Questions' }

  return (
    <div className="overlay" onMouseDown={(e) => e.target === e.currentTarget && onClose()}>
      <div ref={panelRef} className="menu panel" role="dialog" aria-modal="true" aria-labelledby="menu-title">
        <div className="menu-head">
          <div>
            <p className="eyebrow">Krillion Movies</p>
            <h2 id="menu-title" className="menu-title">
              {titles[page]}
            </h2>
          </div>
          {page === 'main' ? (
            <button className="icon-btn" onClick={onClose} aria-label="Close menu">
              {ICONS.close}
            </button>
          ) : (
            <button className="icon-btn" onClick={() => setPage('main')} aria-label="Back to the menu">
              {ICONS.back}
            </button>
          )}
        </div>

        {page === 'main' && (
          <>
            <div className="menu-section">Play</div>
            <div className="menu-grid">
              <Tile icon={ICONS.daily} label="Daily" on={current === 'today'} onClick={() => onGo('today')} />
              <Tile icon={ICONS.board} label="Leaderboard" on={current === 'leaderboard'} onClick={() => onGo('leaderboard')} />
              <Tile icon={ICONS.unlimited} label="Unlimited" soon />
              <Tile icon={ICONS.archive} label="Archive" soon />
              <Tile icon={ICONS.packs} label="Themed packs" soon />
              <Tile icon={ICONS.friends} label="Friends" soon />
            </div>
            <div className="menu-section">You</div>
            <div className="menu-grid">
              <Tile icon={ICONS.stats} label="My stats" on={current === 'history'} onClick={() => (user ? onGo('history') : onSignIn())} />
              <Tile icon={ICONS.settings} label="Settings" onClick={() => setPage('settings')} />
              <Tile icon={ICONS.faq} label="FAQ" onClick={() => setPage('faq')} />
            </div>
            <div className="menu-section">Account</div>
            <div className="menu-account">
              {user ? (
                <>
                  <span>
                    Signed in as <strong>{user.displayName}</strong>
                  </span>
                  <button className="link" onClick={onSignOut}>
                    Sign out
                  </button>
                </>
              ) : (
                <>
                  <span className="muted small">Sign in to keep your stats and appear on the leaderboard.</span>
                  <button className="ghost" onClick={onSignIn}>
                    Sign in
                  </button>
                </>
              )}
            </div>
          </>
        )}

        {page === 'settings' && <SettingsPage />}
        {page === 'faq' && <Faq />}
      </div>
    </div>
  )
}

function Tile({ icon, label, on = false, soon = false, onClick }: { icon: ReactNode; label: string; on?: boolean; soon?: boolean; onClick?: () => void }) {
  return (
    <button className={`tile${on ? ' on' : ''}`} onClick={onClick} disabled={soon} aria-current={on ? 'page' : undefined}>
      {icon}
      {label}
      {soon && <span className="tile-soon">Soon</span>}
    </button>
  )
}

function SettingsPage() {
  const { settings, update } = useSettings()
  return (
    <div>
      <Switch
        label="Calm mode"
        hint="No falling statuettes, curtain or countdown. Your system setting turns it on too."
        checked={settings.reduceMotion}
        onChange={(v) => update({ reduceMotion: v })}
      />
      <Switch label="Film grain" hint="The texture over the picture." checked={settings.grain} onChange={(v) => update({ grain: v })} />
    </div>
  )
}

function Switch({ label, hint, checked, onChange }: { label: string; hint: string; checked: boolean; onChange: (v: boolean) => void }) {
  return (
    <div className="setting">
      <div>
        <div>{label}</div>
        <div className="muted small">{hint}</div>
      </div>
      <button className="switch" role="switch" aria-checked={checked} aria-label={label} onClick={() => onChange(!checked)} />
    </div>
  )
}

function Faq() {
  return (
    <dl className="faq">
      <dt>How are points worked out?</dt>
      <dd>
        Every correct answer scores 10 to 100. The more players pick the same answer, the fewer points it is worth. Early in
        the day, before many people have played, how well known a title is stands in for the crowd.
      </dd>
      <dt>Why did my points change overnight?</dt>
      <dd>Points are provisional while the day runs. At midnight the day closes and every answer is scored against the final count.</dd>
      <dt>What are the tiers?</dt>
      <dd>Extra under 40, Supporting from 40, Lead from 70, Director's Cut from 85 and Best Picture from 90.</dd>
      <dt>Can I play again?</dt>
      <dd>One run a day, the same prompts for everyone. New prompts at midnight UTC.</dd>
      <dt>Where do the movies come from?</dt>
      <dd>
        Titles, people and the prompts' answers come from{' '}
        <a href="https://www.themoviedb.org/" target="_blank" rel="noreferrer">
          TMDB
        </a>
        . This product uses the TMDB API but is not endorsed or certified by TMDB.
      </dd>
    </dl>
  )
}
