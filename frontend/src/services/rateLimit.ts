
export type RateLimitAction =
  | 'login'
  | 'register'
  | 'refresh'
  | 'logout'
  | 'change-password'
  | 'forgot-password'
  | 'reset-password'
  | 'verify-email'
  | 'request-email-verification'
  | 'change-username'

const STORAGE_PREFIX = 'plp-rate-limit:'

const FALLBACK_SECONDS: Record<RateLimitAction, number> = {
  login: 6,
  register: 720,
  refresh: 2,
  logout: 2,
  'change-password': 720,
  'forgot-password': 720,
  'reset-password': 6,
  'verify-email': 6,
  'request-email-verification': 720,
  'change-username': 720,
}

const deadlines = new Map<RateLimitAction, number>()
const listeners = new Set<() => void>()

function notifyListeners(): void {
  for (const listener of listeners) {
    listener()
  }
}

export function subscribeToRateLimits(
  listener: () => void
): () => void {
  listeners.add(listener)

  return () => {
    listeners.delete(listener)
  }
}

export function parseRetryAfter(
  value: string | null,
  fallbackSeconds: number,
  now = Date.now()
): number {
  const normalized = value?.trim()

  if (!normalized) {
    return fallbackSeconds
  }

  if (/^\d+$/.test(normalized)) {
    const seconds = Number(normalized)

    if (Number.isSafeInteger(seconds)) {
      return Math.max(1, seconds)
    }

    return fallbackSeconds
  }

  const date = Date.parse(normalized)

  if (Number.isFinite(date)) {
    return Math.max(1, Math.ceil((date - now) / 1000))
  }

  return fallbackSeconds
}

export function getRateLimitDeadline(
  action: RateLimitAction
): number {
  let deadline = deadlines.get(action) ?? 0

  try {
    const stored = localStorage.getItem(
      `${STORAGE_PREFIX}${action}`
    )

    if (stored !== null) {
      const parsed = Number(stored)

      if (Number.isFinite(parsed)) {
        deadline = Math.max(deadline, parsed)
      }
    }
  } catch {
    // Le stockage peut être indisponible.
  }

  return deadline > Date.now() ? deadline : 0
}

export function getRemainingSeconds(
  action: RateLimitAction
): number {
  return Math.max(
    0,
    Math.ceil((getRateLimitDeadline(action) - Date.now()) / 1000)
  )
}

export function setRateLimit(
  action: RateLimitAction,
  seconds: number
): number {
  const safeSeconds = Number.isFinite(seconds)
    ? Math.max(1, Math.ceil(seconds))
    : FALLBACK_SECONDS[action]

  const deadline = Math.max(
    getRateLimitDeadline(action),
    Date.now() + safeSeconds * 1000
  )

  deadlines.set(action, deadline)

  try {
    localStorage.setItem(
      `${STORAGE_PREFIX}${action}`,
      String(deadline)
    )
  } catch {
    // Le délai reste disponible en mémoire.
  }

  notifyListeners()

  return deadline
}

export function formatRemainingTime(seconds: number): string {
  const total = Math.max(0, Math.ceil(seconds))

  const hours = Math.floor(total / 3600)
  const minutes = Math.floor((total % 3600) / 60)
  const remaining = total % 60

  const mm = String(minutes).padStart(2, '0')
  const ss = String(remaining).padStart(2, '0')

  return hours > 0
    ? `${hours}:${mm}:${ss}`
    : `${mm}:${ss}`
}

export class RateLimitError extends Error {
  readonly action: RateLimitAction
  readonly retryAt: number

  constructor(action: RateLimitAction, retryAt: number) {
    const remaining = Math.max(
      1,
      Math.ceil((retryAt - Date.now()) / 1000)
    )

    super(
      `Trop de tentatives. Réessayez dans ${formatRemainingTime(remaining)}.`
    )

    this.name = 'RateLimitError'
    this.action = action
    this.retryAt = retryAt
  }
}

export function ensureRateLimitAllowed(
  action: RateLimitAction
): void {
  const deadline = getRateLimitDeadline(action)

  if (deadline > Date.now()) {
    throw new RateLimitError(action, deadline)
  }
}

export function handleRateLimitResponse(
  response: Response,
  action: RateLimitAction
): void {
  if (response.status !== 429) {
    return
  }

  const seconds = parseRetryAfter(
    response.headers.get('Retry-After'),
    FALLBACK_SECONDS[action]
  )

  const deadline = setRateLimit(action, seconds)

  throw new RateLimitError(action, deadline)
}

if (typeof window !== 'undefined') {
  window.addEventListener('storage', (event) => {
    if (
      event.key === null ||
      event.key.startsWith(STORAGE_PREFIX)
    ) {
      notifyListeners()
    }
  })
}
