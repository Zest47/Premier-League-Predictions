
import type {
  AuthUser,
  LoginRequest,
  LoginResponse,
  RegisterRequest,
} from '../types/api'

import {
  ensureRateLimitAllowed,
  handleRateLimitResponse,
} from './rateLimit'

let accessToken: string | null = null
let currentUser: AuthUser | null = null

let refreshPromise: Promise<AuthUser | null> | null = null
let authQueue: Promise<unknown> = Promise.resolve()

const listeners = new Set<(user: AuthUser | null) => void>()

function serializeAuth<T>(
  operation: () => Promise<T>
): Promise<T> {
  const result = authQueue.then(async () => {
    if (
      typeof navigator === 'undefined' ||
      !navigator.locks
    ) {
      throw new Error(
        'Votre navigateur ne prend pas en charge la gestion sécurisée des sessions.'
      )
    }

    return navigator.locks.request(
      'plp-auth-session',
      { mode: 'exclusive' },
      operation
    )
  })

  authQueue = result.then(
    () => undefined,
    () => undefined
  )

  return result
}

function notifyListeners() {
  for (const listener of listeners) {
    listener(currentUser)
  }
}

const authChannel =
  typeof window !== 'undefined' &&
  typeof BroadcastChannel !== 'undefined'
    ? new BroadcastChannel('plp-auth-events')
    : null

authChannel?.addEventListener('message', (event) => {
  if (
    event.data?.type === 'logout' ||
    event.data?.type === 'login'
  ) {
    clearSession()
    window.location.reload()
  }
})

export function subscribeToAuth(
  listener: (user: AuthUser | null) => void
): () => void {
  listeners.add(listener)

  return () => {
    listeners.delete(listener)
  }
}

function clearSession() {
  accessToken = null
  currentUser = null
  notifyListeners()
}

function saveSession(data: LoginResponse): AuthUser {
  if (
    typeof data.token !== 'string' ||
    !data.token ||
    typeof data.userId !== 'number' ||
    typeof data.username !== 'string' ||
    typeof data.role !== 'string'
  ) {
    throw new Error('Réponse de connexion invalide.')
  }

  accessToken = data.token

  if (
    currentUser?.userId !== data.userId ||
    currentUser?.username !== data.username ||
    currentUser?.role !== data.role
  ) {
    currentUser = {
      userId: data.userId,
      username: data.username,
      role: data.role,
    }

    notifyListeners()
  }

  return currentUser!
}

export function getAccessToken(): string | null {
  return accessToken
}

export function getCurrentUser(): AuthUser | null {
  return currentUser
}

async function handleTurnstileResponse(
  response: Response
): Promise<void> {
  if (
    response.status !== 400 &&
    response.status !== 503
  ) {
    return
  }

  const data = await response
    .clone()
    .json()
    .catch(() => null)

  if (data?.code === 'TURNSTILE_INVALID') {
    throw new Error(
      'Veuillez renouveler la vérification de sécurité.'
    )
  }

  if (data?.code === 'TURNSTILE_UNAVAILABLE') {
    throw new Error(
      'La vérification de sécurité est temporairement indisponible. Veuillez réessayer.'
    )
  }
}


export function login(
  credentials: LoginRequest
): Promise<AuthUser> {
  return serializeAuth(async () => {
    ensureRateLimitAllowed('login')

    const response = await fetch('/api/auth/login', {
      method: 'POST',
      credentials: 'same-origin',
      cache: 'no-store',
      headers: {
        'Content-Type': 'application/json',
        'X-PLP-CSRF': '1',
      },
      body: JSON.stringify(credentials),
    })

    handleRateLimitResponse(response, 'login')
    await handleTurnstileResponse(response)

    if (response.status === 401) {
      throw new Error('Identifiant ou mot de passe incorrect.')
    }

    if (!response.ok) {
      throw new Error(
        `Erreur de connexion (${response.status}).`
      )
    }

    const data = (await response.json()) as LoginResponse

    const user = saveSession(data)

    authChannel?.postMessage({
      type: 'login',
    })

    return user
  })
}



export function refreshSession(): Promise<AuthUser | null> {
  if (refreshPromise) {
    return refreshPromise
  }

  refreshPromise = serializeAuth(async () => {
    ensureRateLimitAllowed('refresh')

    const response = await fetch('/api/auth/refresh', {
      method: 'POST',
      credentials: 'same-origin',
      cache: 'no-store',
      headers: {
        'X-PLP-CSRF': '1',
      },
    })

    handleRateLimitResponse(response, 'refresh')

    if (response.status === 401) {
      const hadSession = currentUser !== null

      clearSession()

      if (hadSession) {
        authChannel?.postMessage({
          type: 'logout',
        })
      }

      return null
    }

    if (!response.ok) {
      throw new Error(
        `Impossible de renouveler la session (${response.status}).`
      )
    }

    const data = (await response.json()) as LoginResponse

    return saveSession(data)
  }).finally(() => {
    refreshPromise = null
  })

  return refreshPromise
}



export function logout(): Promise<void> {
  return serializeAuth(async () => {
    ensureRateLimitAllowed('logout')

    const response = await fetch('/api/auth/logout', {
      method: 'POST',
      credentials: 'same-origin',
      cache: 'no-store',
      headers: {
        'X-PLP-CSRF': '1',
      },
    })

    handleRateLimitResponse(response, 'logout')

    if (!response.ok) {
      throw new Error(
        'Impossible de terminer la session. Veuillez réessayer.'
      )
    }

    clearSession()

    authChannel?.postMessage({
      type: 'logout',
    })
  })
}



export async function register(
  data: RegisterRequest
): Promise<void> {
  ensureRateLimitAllowed('register')

  const response = await fetch('/api/users', {
    method: 'POST',
    credentials: 'same-origin',
    cache: 'no-store',
    headers: {
      'Content-Type': 'application/json',
    },
    body: JSON.stringify(data),
  })

  handleRateLimitResponse(response, 'register')
  await handleTurnstileResponse(response)

  if (!response.ok) {
    if (response.status === 409) {
      throw new Error(
        'Cet identifiant ou cette adresse email est déjà utilisé.'
      )
    }

    if (response.status === 400) {
      throw new Error(
        'Les informations saisies sont invalides.'
      )
    }

    throw new Error(
      `Erreur lors de l'inscription (${response.status}).`
    )
  }
}


export function changeAccountCredentials(
  action: 'change-username' | 'change-password',
  body: object
): Promise<void> {
  const initialUser = getCurrentUser()

  return serializeAuth(async () => {
    if (
      !initialUser ||
      getCurrentUser() !== initialUser ||
      !accessToken
    ) {
      throw new Error(
        'Votre session a changé. Veuillez vous reconnecter.'
      )
    }

    ensureRateLimitAllowed(action)

    const response = await fetch(`/api/users/${action}`, {
      method: 'POST',
      credentials: 'same-origin',
      cache: 'no-store',
      headers: {
        'Content-Type': 'application/json',
        'Authorization': `Bearer ${accessToken}`,
        'X-PLP-CSRF': '1',
      },
      body: JSON.stringify(body),
    })

    handleRateLimitResponse(response, action)

    if (response.status === 401) {
      throw new Error(
        'Votre session a expiré. Actualisez la page puis réessayez.'
      )
    }

    if (!response.ok) {
      const data = await response.json().catch(() => null)

      throw new Error(
        data?.error ??
        `Impossible de modifier votre compte (${response.status}).`
      )
    }

    if (response.status !== 204) {
      throw new Error('Réponse inattendue du serveur.')
    }

    clearSession()

    authChannel?.postMessage({
      type: 'logout',
    })
  })
}