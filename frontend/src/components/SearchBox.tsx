import { useEffect, useRef, useState } from 'react'
import { api, ApiError, type MediaType, type SearchResult } from '../api'

const DEBOUNCE_MS = 250

const PLACEHOLDER: Record<MediaType, string> = {
  movie: 'Search for a movie…',
  tv: 'Search for a TV show…',
  person: 'Search for a person…',
}

export function resultKey(r: { mediaType: string; tmdbId: number }): string {
  return `${r.mediaType}:${r.tmdbId}`
}

interface Props {
  type: MediaType
  disabled: boolean
  guessed: Set<string>
  onPick: (result: SearchResult) => void
}

/** Autocomplete over /api/search. The player can only answer with something picked from this list. */
export function SearchBox({ type, disabled, guessed, onPick }: Props) {
  const [query, setQuery] = useState('')
  const [results, setResults] = useState<SearchResult[]>([])
  const [active, setActive] = useState(0)
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const inputRef = useRef<HTMLInputElement>(null)

  useEffect(() => {
    if (!disabled) inputRef.current?.focus()
  }, [disabled])

  useEffect(() => {
    const q = query.trim()
    if (!q) {
      setResults([])
      setLoading(false)
      setError(null)
      return
    }
    const controller = new AbortController()
    setLoading(true)
    const timer = setTimeout(() => {
      api
        .search(q, type, controller.signal)
        .then((r) => {
          setResults(r)
          setActive(0)
          setError(null)
        })
        .catch((e: unknown) => {
          if (controller.signal.aborted) return
          setResults([])
          setError(e instanceof ApiError ? e.message : 'Search failed')
        })
        .finally(() => {
          if (!controller.signal.aborted) setLoading(false)
        })
    }, DEBOUNCE_MS)
    return () => {
      clearTimeout(timer)
      controller.abort()
    }
  }, [query, type])

  function pick(r: SearchResult) {
    if (guessed.has(resultKey(r))) return
    onPick(r)
    setQuery('')
    setResults([])
    inputRef.current?.focus()
  }

  function onKeyDown(e: React.KeyboardEvent<HTMLInputElement>) {
    if (e.key === 'ArrowDown') {
      e.preventDefault()
      setActive((i) => Math.min(i + 1, results.length - 1))
    } else if (e.key === 'ArrowUp') {
      e.preventDefault()
      setActive((i) => Math.max(i - 1, 0))
    } else if (e.key === 'Enter') {
      e.preventDefault()
      const r = results[active]
      if (r) pick(r)
    } else if (e.key === 'Escape') {
      setQuery('')
    }
  }

  const open = query.trim().length > 0

  return (
    <div className="search">
      <input
        ref={inputRef}
        className="search-input"
        type="text"
        value={query}
        disabled={disabled}
        placeholder={PLACEHOLDER[type]}
        onChange={(e) => setQuery(e.target.value)}
        onKeyDown={onKeyDown}
        autoComplete="off"
        spellCheck={false}
        role="combobox"
        aria-expanded={open && results.length > 0}
        aria-controls="search-results"
      />
      {open && (
        <ul id="search-results" className="search-results" role="listbox">
          {error && <li className="search-note error">{error}</li>}
          {!error && !loading && results.length === 0 && <li className="search-note">No matches</li>}
          {results.map((r, i) => {
            const used = guessed.has(resultKey(r))
            return (
              <li
                key={resultKey(r)}
                role="option"
                aria-selected={i === active}
                aria-disabled={used}
                className={`search-item${i === active ? ' active' : ''}${used ? ' used' : ''}`}
                onMouseEnter={() => setActive(i)}
                // mousedown instead of click, so the input doesn't lose focus first
                onMouseDown={(e) => {
                  e.preventDefault()
                  pick(r)
                }}
              >
                {r.imageUrl ? <img src={r.imageUrl} alt="" loading="lazy" /> : <div className="noimg" />}
                <span className="search-title">{r.title}</span>
                <span className="search-meta">{r.year ?? r.department ?? ''}</span>
              </li>
            )
          })}
        </ul>
      )}
    </div>
  )
}
