// Types mirror the backend DTOs. Fields the backend leaves out of the JSON are optional here.

export type MediaType = 'movie' | 'tv' | 'person'
export type QuestionState = 'NOT_STARTED' | 'IN_PROGRESS' | 'SOLVED' | 'EXPIRED'

export interface DailyQuestion {
  id: number
  position: number
  text: string
  acceptedType: MediaType
  state: QuestionState
  points?: number
  deadlineAt?: string
  bonusesUsed?: number
  maxBonuses?: number
}

export interface DailyResponse {
  date: string
  serverTime: string
  questions: DailyQuestion[]
}

export interface StartResponse {
  state: Exclude<QuestionState, 'NOT_STARTED'>
  serverTime: string
  deadlineAt?: string
  bonusesUsed?: number
  maxBonuses?: number
  points?: number
}

export type GuessResult = 'CORRECT' | 'WRONG' | 'DUPLICATE_GUESS' | 'EXPIRED' | 'ALREADY_SOLVED'

export interface GuessResponse {
  result: GuessResult
  points?: number
  sharePercent?: number
  serverTime?: string
  deadlineAt?: string
  bonusesUsed?: number
  maxBonuses?: number
}

export interface SearchResult {
  mediaType: MediaType
  tmdbId: number
  title: string
  year?: number | null
  imageUrl?: string | null
  department?: string | null
}

export interface User {
  email: string
  displayName: string
  playerId: string
}

export interface HistoryItem {
  position: number
  text: string
  acceptedType: MediaType
  state: Exclude<QuestionState, 'NOT_STARTED'>
  points: number
  answer?: { mediaType: MediaType; tmdbId: number; title: string }
}

export interface HistoryDay {
  date: string
  finalized: boolean
  points: number
  solved: number
  questionCount: number
  questions: HistoryItem[]
}

export interface HistoryResponse {
  summary: {
    daysPlayed: number
    totalPoints: number
    solved: number
    answered: number
    averagePerDay: number
    bestDay: { date: string; points: number } | null
  }
  days: HistoryDay[]
}

export interface LeaderboardEntry {
  rank: number
  displayName: string
  points: number
  solved: number
  days?: number
  you: boolean
}

export interface LeaderboardResponse {
  scope: 'daily' | 'all-time'
  date?: string
  finalized: boolean
  players: number
  entries: LeaderboardEntry[]
  you?: LeaderboardEntry
}

/** Any non-2xx answer. code and message come from the backend's ApiError body when there is one. */
export class ApiError extends Error {
  readonly status: number
  readonly code: string

  constructor(status: number, code: string, message: string) {
    super(message)
    this.status = status
    this.code = code
  }
}

// ---- anonymous player id ------------------------------------------------------------

const PLAYER_KEY = 'krillion.playerId'

function newUuid(): string {
  if (typeof crypto.randomUUID === 'function') return crypto.randomUUID()
  // fallback for non-secure contexts (e.g. opening the dev server by LAN IP)
  const b = crypto.getRandomValues(new Uint8Array(16))
  b[6] = (b[6] & 0x0f) | 0x40
  b[8] = (b[8] & 0x3f) | 0x80
  const h = Array.from(b, (x) => x.toString(16).padStart(2, '0')).join('')
  return `${h.slice(0, 8)}-${h.slice(8, 12)}-${h.slice(12, 16)}-${h.slice(16, 20)}-${h.slice(20)}`
}

export function playerId(): string {
  let id = localStorage.getItem(PLAYER_KEY)
  if (!id) {
    id = newUuid()
    localStorage.setItem(PLAYER_KEY, id)
  }
  return id
}

/**
 * After logout the old UUID belongs to the account, so the browser starts over as a new
 * anonymous player instead of quietly playing as the account without a session.
 */
export function resetPlayerId(): void {
  localStorage.setItem(PLAYER_KEY, newUuid())
}

// ---- fetch wrapper ------------------------------------------------------------------

const REQUEST_TIMEOUT_MS = 12_000

async function request<T>(method: string, path: string, body?: unknown, signal?: AbortSignal): Promise<T> {
  const headers: Record<string, string> = { 'X-Player-Id': playerId(), Accept: 'application/json' }
  if (body !== undefined) headers['Content-Type'] = 'application/json'

  // a server that hangs shows the error screen after a while instead of loading forever
  const timeout = AbortSignal.timeout(REQUEST_TIMEOUT_MS)
  let res: Response
  try {
    res = await fetch(path, {
      method,
      headers,
      body: body === undefined ? undefined : JSON.stringify(body),
      credentials: 'same-origin',
      signal: signal ? AbortSignal.any([signal, timeout]) : timeout,
    })
  } catch (e) {
    if (signal?.aborted) throw e // the caller cancelled: not an error to show
    if (timeout.aborted) throw new ApiError(0, 'TIMEOUT', 'The server is not answering. Try again in a moment.')
    throw new ApiError(0, 'NETWORK', 'Could not reach the server. Check your connection.')
  }

  if (!res.ok) {
    let code = `HTTP_${res.status}`
    let message = res.statusText || 'Request failed'
    try {
      const err = await res.json()
      if (err && typeof err.message === 'string') message = err.message
      if (err && typeof err.code === 'string') code = err.code
    } catch {
      // no JSON body (e.g. a plain 401 from Spring Security)
    }
    throw new ApiError(res.status, code, message)
  }
  if (res.status === 204) return undefined as T
  return (await res.json()) as T
}

export const api = {
  daily: () => request<DailyResponse>('GET', '/api/daily'),
  start: (questionId: number) => request<StartResponse>('POST', `/api/questions/${questionId}/start`),
  guess: (questionId: number, mediaType: MediaType, tmdbId: number) =>
    request<GuessResponse>('POST', `/api/questions/${questionId}/guess`, { mediaType, tmdbId }),
  search: (q: string, type: MediaType, signal?: AbortSignal) =>
    request<SearchResult[]>('GET', `/api/search?q=${encodeURIComponent(q)}&type=${type}`, undefined, signal),

  me: () => request<User>('GET', '/api/me'),
  history: (days = 30) => request<HistoryResponse>('GET', `/api/me/history?days=${days}`),
  leaderboardDaily: (date?: string) =>
    request<LeaderboardResponse>('GET', `/api/leaderboard/daily${date ? `?date=${date}` : ''}`),
  leaderboardAllTime: () => request<LeaderboardResponse>('GET', '/api/leaderboard/all-time'),
  login: (email: string, password: string) => request<User>('POST', '/api/auth/login', { email, password }),
  register: (email: string, password: string) => request<User>('POST', '/api/auth/register', { email, password }),
  logout: () => request<void>('POST', '/api/auth/logout'),
}

// ---- server clock -------------------------------------------------------------------

/**
 * How far the browser clock is behind the server (ms). The countdown uses
 * serverNow() so a wrong PC clock doesn't show the wrong time left. It is only cosmetic:
 * the server decides whether a guess was in time.
 */
let clockOffsetMs = 0

export function syncClock(serverTime: string | undefined): void {
  if (!serverTime) return
  clockOffsetMs = Date.parse(serverTime) - Date.now()
}

export function serverNow(): number {
  return Date.now() + clockOffsetMs
}
