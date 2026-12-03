interface Env {
  PLP_PROXY_SECRET?: string
}

interface Context {
  request: Request
  env: Env
}

const REFRESH_COOKIE_NAME = 'plp_refresh_token'

const REFRESH_COOKIE_PATHS = new Set([
  '/api/auth/refresh',
  '/api/auth/logout',
])

const SET_COOKIE_PATHS = new Set([
  '/api/auth/login',
  '/api/auth/refresh',
  '/api/auth/logout',
  '/api/users/change-password',
  '/api/users/change-username',
])

const CSRF_PROTECTED_PATHS = new Set([
  '/api/auth/login',
  '/api/auth/refresh',
  '/api/auth/logout',
  '/api/users/change-password',
  '/api/auth/forgot-password',
  '/api/auth/reset-password',
  '/api/auth/verify-email',
  '/api/users/request-email-verification',
  '/api/users/change-username',
])

function extractRefreshCookie(
  cookieHeader: string | null
): string | null {
  if (!cookieHeader) {
    return null
  }

  const matchingCookies = cookieHeader
    .split(';')
    .map((cookie) => cookie.trim())
    .filter((cookie) =>
      cookie.startsWith(`${REFRESH_COOKIE_NAME}=`)
    )

  // Refuser les cookies ambigus ou dupliqués.
  if (matchingCookies.length !== 1) {
    return null
  }

  const token = matchingCookies[0].slice(
    REFRESH_COOKIE_NAME.length + 1
  )

  // Le backend génère des tokens Base64 URL de 43 caractères.
  if (!/^[A-Za-z0-9_-]{43}$/.test(token)) {
    return null
  }

  return `${REFRESH_COOKIE_NAME}=${token}`
}

export const onRequest = async (context: Context): Promise<Response> => {
  const incomingUrl = new URL(context.request.url)

    // Protection CSRF des endpoints d'authentification.
  if (
    context.request.method === 'POST' &&
    CSRF_PROTECTED_PATHS.has(incomingUrl.pathname)
  ) {
    const origin = context.request.headers.get('Origin')
    const csrfHeader = context.request.headers.get('X-PLP-CSRF')

    if (origin !== incomingUrl.origin || csrfHeader !== '1') {
      return new Response(
        JSON.stringify({
          error: 'CSRF validation failed',
        }),
        {
          status: 403,
          headers: {
            'Content-Type': 'application/json; charset=utf-8',
            'Cache-Control': 'no-store',
          },
        }
      )
    }
  }

  const isUserServiceRequest =
    (incomingUrl.pathname === '/api/groups' || (incomingUrl.pathname.startsWith('/api/groups/') && !/^\/api\/groups\/[^/]+\/leaderboard$/.test(incomingUrl.pathname))) ||
    incomingUrl.pathname === '/api/auth' ||
    incomingUrl.pathname.startsWith('/api/auth/') ||
    incomingUrl.pathname === '/api/users' ||
    incomingUrl.pathname.startsWith('/api/users/')

  const targetOrigin = isUserServiceRequest
    ? 'https://plp-user-service.onrender.com'
    : 'https://plp-prediction-service.onrender.com'

  const targetUrl = new URL(targetOrigin)

  targetUrl.pathname = incomingUrl.pathname
  targetUrl.search = incomingUrl.search

  const headers = new Headers(context.request.headers)

  const isSensitiveRequest =
  isUserServiceRequest ||
  headers.has('Authorization') ||
  context.request.method !== 'GET'

  headers.delete('host')
  headers.delete('cookie')

  // Transmettre uniquement le Refresh Token aux endpoints autorisés.
  if (
    isUserServiceRequest &&
    context.request.method === 'POST' &&
    REFRESH_COOKIE_PATHS.has(incomingUrl.pathname)
  ) {
    const refreshCookie = extractRefreshCookie(
      context.request.headers.get('cookie')
    )

    if (refreshCookie) {
      headers.set('cookie', refreshCookie)
    }
  }

  // Ne jamais transmettre les en-têtes d'identification fournis par le client.
  headers.delete('X-PLP-Proxy-Secret')
  headers.delete('X-PLP-Client-IP')

  if (isUserServiceRequest && context.env.PLP_PROXY_SECRET) {
    const clientIp = context.request.headers.get('CF-Connecting-IP')

    if (clientIp) {
      headers.set('X-PLP-Proxy-Secret', context.env.PLP_PROXY_SECRET)
      headers.set('X-PLP-Client-IP', clientIp)
    }
  }

  const requestInit: RequestInit & { duplex: 'half' } = {
    method: context.request.method,
    headers,
    body:
      context.request.method === 'GET' ||
      context.request.method === 'HEAD'
        ? undefined
        : context.request.body,
    redirect: 'manual',
    duplex: 'half',
  }

  const upstreamRequest = new Request(
    targetUrl.toString(),
    requestInit
  )

  const response = await fetch(
    upstreamRequest,
    isSensitiveRequest
      ? { cache: 'no-store' }
      : undefined
  )

  const responseHeaders = new Headers(response.headers)

  // Supprimer tous les cookies provenant du backend par défaut.
  responseHeaders.delete('set-cookie')

  // Autoriser uniquement le cookie de session sur les endpoints prévus.
  if (
    isUserServiceRequest &&
    context.request.method === 'POST' &&
    SET_COOKIE_PATHS.has(incomingUrl.pathname)
  ) {
    const refreshCookies = response.headers
      .getSetCookie()
      .filter((cookie) =>
        cookie.startsWith(`${REFRESH_COOKIE_NAME}=`)
      )

    // Refuser les réponses contenant plusieurs cookies de session.
    if (refreshCookies.length === 1) {
      responseHeaders.append('set-cookie', refreshCookies[0])
    }
  }

  // Empêcher la mise en cache des réponses sensibles.
  if (
    isSensitiveRequest ||
    responseHeaders.has('set-cookie')
  ) {
    responseHeaders.set('Cache-Control', 'no-store')
    responseHeaders.set('Pragma', 'no-cache')
    responseHeaders.set('Expires', '0')
    responseHeaders.set('CDN-Cache-Control', 'no-store')
    responseHeaders.set('Cloudflare-CDN-Cache-Control', 'no-store')

    responseHeaders.delete('ETag')
    responseHeaders.delete('Last-Modified')
  }

  return new Response(response.body, {
    status: response.status,
    headers: responseHeaders,
  })
}
