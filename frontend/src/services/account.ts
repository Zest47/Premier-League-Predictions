
import { authenticatedFetch } from './api'
import { changeAccountCredentials } from './auth'

import {
  ensureRateLimitAllowed,
  handleRateLimitResponse,
  type RateLimitAction,
} from './rateLimit'

export interface EmailStatus {
  email: string
  emailVerified: boolean
  verificationEnabled: boolean
}

interface AccountResponse {
  message: string
}

async function parseResponse<T>(
  response: Response
): Promise<T> {
  const data = await response.json().catch(() => null)

  if (!response.ok) {
    throw new Error(
      data?.error ??
      `Une erreur est survenue (${response.status}).`
    )
  }

  return data as T
}

async function accountPost(
  endpoint: string,
  action: RateLimitAction,
  body: object,
  authenticated = false
): Promise<AccountResponse> {
  ensureRateLimitAllowed(action)

  const options: RequestInit = {
    method: 'POST',
    credentials: 'same-origin',
    cache: 'no-store',
    headers: {
      'Content-Type': 'application/json',
      'X-PLP-CSRF': '1',
    },
    body: JSON.stringify(body),
  }

  const response = authenticated
    ? await authenticatedFetch(endpoint, options)
    : await fetch(endpoint, options)

  handleRateLimitResponse(response, action)

  return parseResponse<AccountResponse>(response)
}

export function forgotPassword(
  email: string,
  turnstileToken?: string
): Promise<AccountResponse> {
  return accountPost(
    '/api/auth/forgot-password',
    'forgot-password',
    { email, turnstileToken }
  )
}

export function resetPassword(
  token: string,
  newPassword: string
): Promise<AccountResponse> {
  return accountPost(
    '/api/auth/reset-password',
    'reset-password',
    { token, newPassword }
  )
}

export function verifyEmail(
  token: string
): Promise<AccountResponse> {
  return accountPost(
    '/api/auth/verify-email',
    'verify-email',
    { token }
  )
}

export function requestEmailVerification(
  currentPassword: string,
  turnstileToken?: string
): Promise<AccountResponse> {
  return accountPost(
    '/api/users/request-email-verification',
    'request-email-verification',
    { currentPassword, turnstileToken },
    true
  )
}

export async function getEmailStatus(): Promise<EmailStatus> {
  const response = await authenticatedFetch(
    '/api/users/me/email-status'
  )

  return parseResponse<EmailStatus>(response)
}


export interface UsernameStatus {
  username: string
  canChange: boolean
  lastChangedAt: string | null
  nextChangeAt: string | null
}

export async function getUsernameStatus(): Promise<UsernameStatus> {
  const response = await authenticatedFetch(
    '/api/users/me/username-status'
  )

  return parseResponse<UsernameStatus>(response)
}

export function changeUsername(
  newUsername: string,
  currentPassword: string
): Promise<void> {
  return changeAccountCredentials(
    'change-username',
    {
      newUsername,
      currentPassword,
    }
  )
}

export function changePassword(
  currentPassword: string,
  newPassword: string
): Promise<void> {
  return changeAccountCredentials(
    'change-password',
    {
      currentPassword,
      newPassword,
    }
  )
}