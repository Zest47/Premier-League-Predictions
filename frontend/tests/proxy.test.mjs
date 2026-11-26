
import { test } from 'node:test'
import assert from 'node:assert/strict'
import { onRequest } from '../functions/api/[[path]].ts'

const FRONTEND_ORIGIN = 'https://plp.example.com'
const USER_SERVICE = 'https://plp-user-service.onrender.com'
const PREDICTION_SERVICE = 'https://plp-prediction-service.onrender.com'

const TEST_SECRET = 'fake-proxy-secret-for-tests'
const TEST_IP = '203.0.113.10'
const TEST_TOKEN = 'A'.repeat(43)

const COOKIE_NAME = 'plp_refresh_token'

async function executeProxy({
  path,
  method = 'GET',
  headers = {},
  body,
  upstreamStatus = 200,
  upstreamHeaders = {},
  upstreamBody = '{}',
  env = { PLP_PROXY_SECRET: TEST_SECRET },
}) {
  const calls = []
  const originalFetch = globalThis.fetch

  globalThis.fetch = async (request, options) => {
    calls.push({ request, options })

    return new Response(
      [204, 205, 304].includes(upstreamStatus)
        ? null
        : upstreamBody,
      {
        status: upstreamStatus,
        headers: upstreamHeaders,
      }
    )
  }

  try {
    const request = new Request(
      `${FRONTEND_ORIGIN}${path}`,
      {
        method,
        headers,
        body,
      }
    )

    const response = await onRequest({
      request,
      env,
    })

    return { response, calls }
  } finally {
    globalThis.fetch = originalFetch
  }
}

// TEST 1 — Routage des microservices

test('routes auth and users requests to user-service', async () => {
  for (const path of [
    '/api/auth',
    '/api/auth/login',
    '/api/users',
    '/api/users/123',
  ]) {
    const { response, calls } = await executeProxy({
      path,
    })

    assert.equal(response.status, 200)
    assert.equal(calls.length, 1)
    assert.equal(
      new URL(calls[0].request.url).origin,
      USER_SERVICE
    )
  }
})

test('routes prediction requests to prediction-service', async () => {
  for (const path of [
    '/api/matches',
    '/api/predictions',
    '/api/leaderboard',
  ]) {
    const { response, calls } = await executeProxy({
      path,
    })

    assert.equal(response.status, 200)
    assert.equal(calls.length, 1)
    assert.equal(
      new URL(calls[0].request.url).origin,
      PREDICTION_SERVICE
    )
  }
})

test('preserves path and query parameters', async () => {
  const { calls } = await executeProxy({
    path: '/api/matches?gameweek=12',
  })

  assert.equal(
    calls[0].request.url,
    `${PREDICTION_SERVICE}/api/matches?gameweek=12`
  )
})



// TEST 2 — Transmission sélective du Refresh Token

test('forwards refresh cookie to refresh and logout', async () => {
  for (const path of [
    '/api/auth/refresh',
    '/api/auth/logout',
  ]) {
    const { response, calls } = await executeProxy({
      path,
      method: 'POST',
      headers: {
        Origin: FRONTEND_ORIGIN,
        'X-PLP-CSRF': '1',
        Cookie: `${COOKIE_NAME}=${TEST_TOKEN}`,
      },
    })

    assert.equal(response.status, 200)
    assert.equal(calls.length, 1)
    assert.equal(
      calls[0].request.headers.get('cookie'),
      `${COOKIE_NAME}=${TEST_TOKEN}`
    )
  }
})

test('does not forward refresh cookie to other endpoints', async () => {
  for (const path of [
    '/api/auth/login',
    '/api/users',
    '/api/users/change-password',
    '/api/predictions',
  ]) {
    const { response, calls } = await executeProxy({
      path,
      method: 'POST',
      headers: {
        Origin: FRONTEND_ORIGIN,
        'X-PLP-CSRF': '1',
        Cookie: `${COOKIE_NAME}=${TEST_TOKEN}`,
      },
    })

    assert.equal(response.status, 200)
    assert.equal(calls.length, 1)
    assert.equal(
      calls[0].request.headers.has('cookie'),
      false
    )
  }
})

test('does not forward refresh cookie on GET requests', async () => {
  const { calls } = await executeProxy({
    path: '/api/auth/refresh',
    method: 'GET',
    headers: {
      Cookie: `${COOKIE_NAME}=${TEST_TOKEN}`,
    },
  })

  assert.equal(calls.length, 1)
  assert.equal(
    calls[0].request.headers.has('cookie'),
    false
  )
})

// TEST 3 — Suppression des cookies étrangers

test('strips unrelated cookies and preserves refresh cookie', async () => {
  const { calls } = await executeProxy({
    path: '/api/auth/refresh',
    method: 'POST',
    headers: {
      Origin: FRONTEND_ORIGIN,
      'X-PLP-CSRF': '1',
      Cookie:
        `analytics=123; ${COOKIE_NAME}=${TEST_TOKEN}; preferences=dark`,
    },
  })

  assert.equal(calls.length, 1)
  assert.equal(
    calls[0].request.headers.get('cookie'),
    `${COOKIE_NAME}=${TEST_TOKEN}`
  )
})

test('does not forward unrelated cookies alone', async () => {
  const { calls } = await executeProxy({
    path: '/api/auth/refresh',
    method: 'POST',
    headers: {
      Origin: FRONTEND_ORIGIN,
      'X-PLP-CSRF': '1',
      Cookie: 'analytics=123; preferences=dark',
    },
  })

  assert.equal(calls.length, 1)
  assert.equal(
    calls[0].request.headers.has('cookie'),
    false
  )
})

// TEST 4 — Refresh Tokens invalides

test('rejects malformed refresh cookies', async () => {
  for (const invalidToken of [
    '',
    'invalid-token',
    'A'.repeat(42),
    'A'.repeat(44),
    'A'.repeat(42) + '+',
    'A'.repeat(42) + '/',
    'A'.repeat(42) + '=',
  ]) {
    const { calls } = await executeProxy({
      path: '/api/auth/refresh',
      method: 'POST',
      headers: {
        Origin: FRONTEND_ORIGIN,
        'X-PLP-CSRF': '1',
        Cookie: `${COOKIE_NAME}=${invalidToken}`,
      },
    })

    assert.equal(calls.length, 1)
    assert.equal(
      calls[0].request.headers.has('cookie'),
      false
    )
  }
})

// TEST 5 — Refresh Tokens dupliqués

test('rejects duplicate refresh cookies', async () => {
  for (const secondToken of [
    TEST_TOKEN,
    'B'.repeat(43),
  ]) {
    const { calls } = await executeProxy({
      path: '/api/auth/refresh',
      method: 'POST',
      headers: {
        Origin: FRONTEND_ORIGIN,
        'X-PLP-CSRF': '1',
        Cookie:
          `${COOKIE_NAME}=${TEST_TOKEN}; ${COOKIE_NAME}=${secondToken}`,
      },
    })

    assert.equal(calls.length, 1)
    assert.equal(
      calls[0].request.headers.has('cookie'),
      false
    )
  }
})


// ======================================================
// Configuration commune
// ======================================================

const AUTH_HEADERS = {
  Origin: FRONTEND_ORIGIN,
  'X-PLP-CSRF': '1',
}

const SESSION_COOKIE =
  `${COOKIE_NAME}=${TEST_TOKEN}; Path=/api/auth; ` +
  'Max-Age=2592000; HttpOnly; Secure; SameSite=Lax'

const CLEAR_COOKIE =
  `${COOKIE_NAME}=; Path=/api/auth; Max-Age=0; ` +
  'Expires=Thu, 01 Jan 1970 00:00:00 GMT; ' +
  'HttpOnly; Secure; SameSite=Lax'

const PROTECTED_PATHS = [
  '/api/auth/login',
  '/api/auth/refresh',
  '/api/auth/logout',
  '/api/users/change-password',
]

// ======================================================
// TEST 6 — Transmission des Set-Cookie
// ======================================================

test('forwards session Set-Cookie on authorized endpoints', async () => {
  for (const path of PROTECTED_PATHS) {
    const { response, calls } = await executeProxy({
      path,
      method: 'POST',
      headers: AUTH_HEADERS,
      upstreamHeaders: {
        'Set-Cookie': SESSION_COOKIE,
      },
    })

    assert.equal(calls.length, 1)
    assert.equal(response.status, 200)
    assert.deepEqual(
      response.headers.getSetCookie(),
      [SESSION_COOKIE]
    )
  }
})

test('blocks Set-Cookie on unauthorized endpoints', async () => {
  for (const path of [
    '/api/users',
    '/api/predictions',
    '/api/matches',
  ]) {
    const { response } = await executeProxy({
      path,
      method: 'POST',
      headers: AUTH_HEADERS,
      upstreamHeaders: {
        'Set-Cookie': SESSION_COOKIE,
      },
    })

    assert.equal(
      response.headers.has('set-cookie'),
      false
    )
  }
})

test('blocks Set-Cookie on GET requests', async () => {
  const { response } = await executeProxy({
    path: '/api/auth/login',
    upstreamHeaders: {
      'Set-Cookie': SESSION_COOKIE,
    },
  })

  assert.equal(
    response.headers.has('set-cookie'),
    false
  )
})

test('strips unrelated upstream cookies', async () => {
  const { response } = await executeProxy({
    path: '/api/auth/login',
    method: 'POST',
    headers: AUTH_HEADERS,
    upstreamHeaders: [
      ['Set-Cookie', 'analytics=123; Path=/'],
      ['Set-Cookie', SESSION_COOKIE],
      ['Set-Cookie', 'preferences=dark; Path=/'],
    ],
  })

  assert.deepEqual(
    response.headers.getSetCookie(),
    [SESSION_COOKIE]
  )
})

test('blocks duplicate session Set-Cookie headers', async () => {
  const { response } = await executeProxy({
    path: '/api/auth/refresh',
    method: 'POST',
    headers: AUTH_HEADERS,
    upstreamHeaders: [
      ['Set-Cookie', SESSION_COOKIE],
      ['Set-Cookie', SESSION_COOKIE],
    ],
  })

  assert.equal(
    response.headers.has('set-cookie'),
    false
  )
})

// ======================================================
// TEST 7 — Suppression des cookies
// ======================================================

test('preserves cookie deletion on logout', async () => {
  const { response } = await executeProxy({
    path: '/api/auth/logout',
    method: 'POST',
    headers: AUTH_HEADERS,
    upstreamStatus: 204,
    upstreamHeaders: {
      'Set-Cookie': CLEAR_COOKIE,
    },
  })

  assert.equal(response.status, 204)
  assert.deepEqual(
    response.headers.getSetCookie(),
    [CLEAR_COOKIE]
  )
  assert.equal(await response.text(), '')
})

test('preserves cookie deletion on failed refresh', async () => {
  const { response } = await executeProxy({
    path: '/api/auth/refresh',
    method: 'POST',
    headers: AUTH_HEADERS,
    upstreamStatus: 401,
    upstreamHeaders: {
      'Set-Cookie': CLEAR_COOKIE,
    },
  })

  assert.equal(response.status, 401)
  assert.deepEqual(
    response.headers.getSetCookie(),
    [CLEAR_COOKIE]
  )
})

test('preserves cookie deletion after password change', async () => {
  const { response } = await executeProxy({
    path: '/api/users/change-password',
    method: 'POST',
    headers: AUTH_HEADERS,
    upstreamStatus: 204,
    upstreamHeaders: {
      'Set-Cookie': CLEAR_COOKIE,
    },
  })

  assert.equal(response.status, 204)
  assert.deepEqual(
    response.headers.getSetCookie(),
    [CLEAR_COOKIE]
  )
})

// ======================================================
// TEST 8 — Origin et CSRF valides
// ======================================================

test('allows valid same-origin authentication requests', async () => {
  for (const path of PROTECTED_PATHS) {
    const { response, calls } = await executeProxy({
      path,
      method: 'POST',
      headers: AUTH_HEADERS,
    })

    assert.equal(response.status, 200)
    assert.equal(calls.length, 1)

    assert.equal(
      calls[0].request.headers.get('X-PLP-CSRF'),
      '1'
    )
  }
})

// ======================================================
// TEST 9 — Origin externe
// ======================================================

test('rejects external origins without contacting upstream', async () => {
  for (const path of PROTECTED_PATHS) {
    for (const origin of [
      'https://external.example.com',
      'https://plp.example.com.external.example.com',
      'http://plp.example.com',
      'null',
    ]) {
      const { response, calls } = await executeProxy({
        path,
        method: 'POST',
        headers: {
          Origin: origin,
          'X-PLP-CSRF': '1',
        },
      })

      assert.equal(response.status, 403)
      assert.equal(calls.length, 0)
      assert.equal(
        response.headers.get('Cache-Control'),
        'no-store'
      )

      assert.deepEqual(await response.json(), {
        error: 'CSRF validation failed',
      })
    }
  }
})

// ======================================================
// TEST 10 — Origin absente
// ======================================================

test('rejects missing Origin headers', async () => {
  for (const path of PROTECTED_PATHS) {
    const { response, calls } = await executeProxy({
      path,
      method: 'POST',
      headers: {
        'X-PLP-CSRF': '1',
      },
    })

    assert.equal(response.status, 403)
    assert.equal(calls.length, 0)
  }
})

// ======================================================
// TEST 11 — CSRF absent ou incorrect
// ======================================================

test('rejects missing CSRF headers', async () => {
  for (const path of PROTECTED_PATHS) {
    const { response, calls } = await executeProxy({
      path,
      method: 'POST',
      headers: {
        Origin: FRONTEND_ORIGIN,
      },
    })

    assert.equal(response.status, 403)
    assert.equal(calls.length, 0)
  }
})

test('rejects incorrect CSRF headers', async () => {
  for (const path of PROTECTED_PATHS) {
    for (const value of ['', '0', '2', 'invalid']) {
      const { response, calls } = await executeProxy({
        path,
        method: 'POST',
        headers: {
          Origin: FRONTEND_ORIGIN,
          'X-PLP-CSRF': value,
        },
      })

      assert.equal(response.status, 403)
      assert.equal(calls.length, 0)
    }
  }
})

test('does not require CSRF on public registration', async () => {
  const { response, calls } = await executeProxy({
    path: '/api/users',
    method: 'POST',
  })

  assert.equal(response.status, 200)
  assert.equal(calls.length, 1)
})

// ======================================================
// TEST 12 — Protection des en-têtes proxy
// ======================================================

test('replaces spoofed proxy identification headers', async () => {
  const { calls } = await executeProxy({
    path: '/api/auth/login',
    method: 'POST',
    headers: {
      ...AUTH_HEADERS,
      'CF-Connecting-IP': TEST_IP,
      'X-PLP-Proxy-Secret': 'fake-client-secret',
      'X-PLP-Client-IP': '192.0.2.99',
    },
  })

  assert.equal(calls.length, 1)

  const headers = calls[0].request.headers

  assert.equal(
    headers.get('X-PLP-Proxy-Secret'),
    TEST_SECRET
  )

  assert.equal(
    headers.get('X-PLP-Client-IP'),
    TEST_IP
  )
})

test('does not forward proxy credentials to prediction-service', async () => {
  const { calls } = await executeProxy({
    path: '/api/predictions',
    headers: {
      'CF-Connecting-IP': TEST_IP,
      'X-PLP-Proxy-Secret': 'fake-client-secret',
      'X-PLP-Client-IP': '192.0.2.99',
    },
  })

  const headers = calls[0].request.headers

  assert.equal(
    headers.has('X-PLP-Proxy-Secret'),
    false
  )

  assert.equal(
    headers.has('X-PLP-Client-IP'),
    false
  )
})

test('does not trust client proxy headers when secret is missing', async () => {
  const { calls } = await executeProxy({
    path: '/api/auth/login',
    method: 'POST',
    env: {},
    headers: {
      ...AUTH_HEADERS,
      'CF-Connecting-IP': TEST_IP,
      'X-PLP-Proxy-Secret': 'fake-client-secret',
      'X-PLP-Client-IP': '192.0.2.99',
    },
  })

  const headers = calls[0].request.headers

  assert.equal(
    headers.has('X-PLP-Proxy-Secret'),
    false
  )

  assert.equal(
    headers.has('X-PLP-Client-IP'),
    false
  )
})

test('does not add proxy credentials when Cloudflare IP is missing', async () => {
  const { calls } = await executeProxy({
    path: '/api/auth/login',
    method: 'POST',
    headers: {
      ...AUTH_HEADERS,
      'X-PLP-Proxy-Secret': 'fake-client-secret',
      'X-PLP-Client-IP': '192.0.2.99',
    },
  })

  const headers = calls[0].request.headers

  assert.equal(
    headers.has('X-PLP-Proxy-Secret'),
    false
  )

  assert.equal(
    headers.has('X-PLP-Client-IP'),
    false
  )
})

// ======================================================
// TEST 13 — Protection contre la mise en cache
// ======================================================

function assertNoCache(response, calls) {
  assert.equal(calls.length, 1)

  assert.equal(
    calls[0].options?.cache,
    'no-store'
  )

  assert.equal(
    response.headers.get('Cache-Control'),
    'no-store'
  )

  assert.equal(
    response.headers.get('CDN-Cache-Control'),
    'no-store'
  )

  assert.equal(
    response.headers.get('Cloudflare-CDN-Cache-Control'),
    'no-store'
  )

  assert.equal(
    response.headers.get('Pragma'),
    'no-cache'
  )

  assert.equal(response.headers.get('Expires'), '0')
  assert.equal(response.headers.has('ETag'), false)
  assert.equal(response.headers.has('Last-Modified'), false)
}

const CACHEABLE_HEADERS = {
  'Cache-Control': 'public, max-age=3600',
  ETag: '"test-etag"',
  'Last-Modified': 'Thu, 26 Nov 2026 12:00:00 GMT',
}

test('disables caching for authentication responses', async () => {
  for (const path of PROTECTED_PATHS) {
    const { response, calls } = await executeProxy({
      path,
      method: 'POST',
      headers: AUTH_HEADERS,
      upstreamHeaders: CACHEABLE_HEADERS,
    })

    assertNoCache(response, calls)
  }
})

test('disables caching for all user-service requests', async () => {
  for (const path of [
    '/api/users',
    '/api/users/123',
    '/api/users/username/test',
  ]) {
    const { response, calls } = await executeProxy({
      path,
      upstreamHeaders: CACHEABLE_HEADERS,
    })

    assertNoCache(response, calls)
  }
})

test('disables caching for authenticated prediction requests', async () => {
  const { response, calls } = await executeProxy({
    path: '/api/predictions',
    headers: {
      Authorization: 'Bearer fake-test-jwt',
    },
    upstreamHeaders: CACHEABLE_HEADERS,
  })

  assertNoCache(response, calls)

  assert.equal(
    calls[0].request.headers.get('Authorization'),
    'Bearer fake-test-jwt'
  )
})

test('disables caching for non-GET requests', async () => {
  for (const method of [
    'POST',
    'PUT',
    'PATCH',
    'DELETE',
    'HEAD',
  ]) {
    const { response, calls } = await executeProxy({
      path: '/api/predictions',
      method,
      upstreamHeaders: CACHEABLE_HEADERS,
    })

    assertNoCache(response, calls)
  }
})

test('disables caching for authentication errors', async () => {
  for (const status of [400, 401, 403, 429, 500]) {
    const { response, calls } = await executeProxy({
      path: '/api/auth/login',
      method: 'POST',
      headers: AUTH_HEADERS,
      upstreamStatus: status,
      upstreamHeaders: CACHEABLE_HEADERS,
    })

    assert.equal(response.status, status)
    assertNoCache(response, calls)
  }
})

// ======================================================
// TEST 14 — Cache des données publiques
// ======================================================

test('preserves public cache headers', async () => {
  for (const path of [
    '/api/matches',
    '/api/leaderboard',
  ]) {
    const { response, calls } = await executeProxy({
      path,
      upstreamHeaders: CACHEABLE_HEADERS,
    })

    assert.equal(calls.length, 1)
    assert.equal(calls[0].options, undefined)

    assert.equal(
      response.headers.get('Cache-Control'),
      'public, max-age=3600'
    )

    assert.equal(
      response.headers.get('ETag'),
      '"test-etag"'
    )

    assert.equal(
      response.headers.get('Last-Modified'),
      CACHEABLE_HEADERS['Last-Modified']
    )
  }
})

test('does not introduce caching when upstream has no cache policy', async () => {
  const { response, calls } = await executeProxy({
    path: '/api/matches',
  })

  assert.equal(calls[0].options, undefined)

  assert.equal(
    response.headers.has('Cache-Control'),
    false
  )
})

test('never allows request paths to override upstream origin', async () => {
  const { calls } = await executeProxy({
    path: '//external.example.com/api/test',
    headers: {
      Authorization: 'Bearer fake-test-jwt',
    },
  })

  assert.equal(calls.length, 1)

  assert.equal(
    new URL(calls[0].request.url).origin,
    PREDICTION_SERVICE
  )
})

test('forwards login JSON body unchanged', async () => {
  const body = JSON.stringify({
    username: 'test-user',
    password: 'fake-test-password',
  })

  const { calls } = await executeProxy({
    path: '/api/auth/login',
    method: 'POST',
    headers: {
      ...AUTH_HEADERS,
      'Content-Type': 'application/json',
    },
    body,
  })

  assert.equal(calls.length, 1)
  assert.equal(await calls[0].request.text(), body)
  assert.equal(
    calls[0].request.headers.get('Content-Type'),
    'application/json'
  )
})

test('forwards registration JSON body unchanged', async () => {
  const body = JSON.stringify({
    username: 'test-user',
    email: 'test@example.com',
    password: 'fake-test-password',
  })

  const { calls } = await executeProxy({
    path: '/api/users',
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    body,
  })

  assert.equal(calls.length, 1)
  assert.equal(await calls[0].request.text(), body)
})

test('forwards prediction JSON body unchanged', async () => {
  const body = JSON.stringify({
    matchId: 1,
    homeScore: 2,
    awayScore: 1,
  })

  const { calls } = await executeProxy({
    path: '/api/predictions',
    method: 'POST',
    headers: {
      Authorization: 'Bearer fake-test-token',
      'Content-Type': 'application/json',
    },
    body,
  })

  assert.equal(calls.length, 1)
  assert.equal(await calls[0].request.text(), body)
})

test('preserves Retry-After on rate limited responses', async () => {
  const { response } = await executeProxy({
    path: '/api/auth/login',
    method: 'POST',
    headers: AUTH_HEADERS,
    upstreamStatus: 429,
    upstreamHeaders: {
      'Retry-After': '30',
      'Content-Type': 'application/json',
    },
    upstreamBody: JSON.stringify({
      error: 'Too many requests',
    }),
  })

  assert.equal(response.status, 429)
  assert.equal(response.headers.get('Retry-After'), '30')
  assert.equal(response.headers.get('Cache-Control'), 'no-store')
})