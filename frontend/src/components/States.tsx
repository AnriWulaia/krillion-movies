import type { ReactNode } from 'react'

/** A reel turning while something loads. */
export function LoadingState({ label = 'Loading' }: { label?: string }) {
  return (
    <div className="state" role="status">
      <div className="loading-reel" aria-hidden="true" />
      <p className="muted" style={{ marginTop: 16 }}>
        {label}…
      </p>
    </div>
  )
}

const JAMMED = (
  <svg viewBox="0 0 56 56" fill="none" stroke="currentColor" strokeWidth="2.4" aria-hidden="true">
    <circle cx="28" cy="28" r="22" />
    <circle cx="28" cy="28" r="4" />
    <circle cx="28" cy="15" r="5" />
    <circle cx="28" cy="41" r="5" />
    <circle cx="15" cy="28" r="5" />
    <circle cx="41" cy="28" r="5" />
    <path d="M8 48 48 8" stroke="var(--velvet-hi)" strokeWidth="3" />
  </svg>
)

/** Something went wrong: say so plainly, offer the one way forward. */
export function ErrorState({ message, onRetry, title = 'The projector jammed' }: { message: string; onRetry?: () => void; title?: string }) {
  return (
    <div className="state panel" role="alert">
      {JAMMED}
      <h2>{title}</h2>
      <p>{message}</p>
      {onRetry && (
        <button className="primary" onClick={onRetry}>
          Try again
        </button>
      )}
    </div>
  )
}

/** Nothing to show yet. */
export function EmptyState({ title, children, action }: { title: string; children: ReactNode; action?: ReactNode }) {
  return (
    <div className="state panel">
      <svg viewBox="0 0 56 56" fill="none" stroke="currentColor" strokeWidth="2.4" aria-hidden="true">
        <rect x="8" y="14" width="40" height="30" rx="3" />
        <path d="M8 22h40M14 14l-4 8M24 14l-4 8M34 14l-4 8M44 14l-4 8" />
      </svg>
      <h2>{title}</h2>
      <p>{children}</p>
      {action}
    </div>
  )
}
