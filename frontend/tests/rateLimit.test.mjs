
import { test } from 'node:test'
import assert from 'node:assert/strict'

import {
  parseRetryAfter,
  formatRemainingTime,
  getRemainingSeconds,
  setRateLimit,
  ensureRateLimitAllowed,
  handleRateLimitResponse,
  subscribeToRateLimits,
  RateLimitError,
} from '../src/services/rateLimit.ts'

test('parses Retry-After seconds', () => {
  assert.equal(parseRetryAfter('6', 60), 6)
})

test('parses registration retry delay', () => {
  assert.equal(parseRetryAfter('720', 60), 720)
})

test('parses Retry-After HTTP date', () => {
  const now = Date.parse('Tue, 01 Dec 2026 12:00:00 GMT')

  assert.equal(
    parseRetryAfter(
      'Tue, 01 Dec 2026 12:00:30 GMT',
      60,
      now
    ),
    30
  )
})

test('handles missing Retry-After', () => {
  assert.equal(parseRetryAfter(null, 6), 6)
})

test('handles invalid Retry-After', () => {
  assert.equal(parseRetryAfter('invalid', 6), 6)
})

test('handles zero seconds', () => {
  assert.equal(parseRetryAfter('0', 6), 1)
})

test('handles past HTTP date', () => {
  const now = Date.parse('Tue, 01 Dec 2026 12:00:00 GMT')

  assert.equal(
    parseRetryAfter(
      'Tue, 01 Dec 2026 11:59:00 GMT',
      6,
      now
    ),
    1
  )
})

test('formats seconds', () => {
  assert.equal(formatRemainingTime(6), '00:06')
})

test('formats minutes', () => {
  assert.equal(formatRemainingTime(720), '12:00')
})

test('formats hours', () => {
  assert.equal(formatRemainingTime(3661), '1:01:01')
})

test('formats expired cooldown', () => {
  assert.equal(formatRemainingTime(-5), '00:00')
})

test('allows actions without a cooldown', () => {
  assert.doesNotThrow(() => {
    ensureRateLimitAllowed('login')
  })
})

test('ignores successful HTTP responses', () => {
  assert.doesNotThrow(() => {
    handleRateLimitResponse(
      new Response(null, { status: 200 }),
      'login'
    )
  })
})

test('ignores unauthorized HTTP responses', () => {
  assert.doesNotThrow(() => {
    handleRateLimitResponse(
      new Response(null, { status: 401 }),
      'login'
    )
  })
})

test('creates cooldown on HTTP 429', () => {
  const response = new Response(null, {
    status: 429,
    headers: {
      'Retry-After': '6',
    },
  })

  assert.throws(
    () => handleRateLimitResponse(response, 'login'),
    RateLimitError
  )

  assert.ok(getRemainingSeconds('login') > 0)
})

test('blocks requests during cooldown', () => {
  setRateLimit('register', 720)

  assert.throws(
    () => ensureRateLimitAllowed('register'),
    RateLimitError
  )
})

test('keeps rate limits independent', () => {
  assert.equal(getRemainingSeconds('refresh'), 0)

  assert.doesNotThrow(() => {
    ensureRateLimitAllowed('refresh')
  })
})

test('does not shorten an existing cooldown', () => {
  const first = setRateLimit('logout', 60)
  const second = setRateLimit('logout', 2)

  assert.equal(first, second)
})

test('notifies subscribers', () => {
  let notifications = 0

  const unsubscribe = subscribeToRateLimits(() => {
    notifications++
  })

  setRateLimit('change-password', 10)

  assert.equal(notifications, 1)

  unsubscribe()

  setRateLimit('change-password', 20)

  assert.equal(notifications, 1)
})

test('uses fallback when Retry-After is absent', () => {
  const response = new Response(null, {
    status: 429,
  })

  assert.throws(
    () => handleRateLimitResponse(response, 'refresh'),
    RateLimitError
  )

  assert.ok(getRemainingSeconds('refresh') > 0)
})
