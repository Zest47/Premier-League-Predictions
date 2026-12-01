
import { useEffect, useState, type ReactNode } from 'react'

import type { AuthUser, LoginRequest } from '../types/api'

import { useRateLimit } from '../hooks/useRateLimit'
import RateLimitNotice from '../components/RateLimitNotice'

import {
  login as loginRequest,
  logout as logoutRequest,
  refreshSession,
  getCurrentUser,
  subscribeToAuth,
} from '../services/auth'

import { AuthContext } from './auth-context'

export function AuthProvider({
  children,
}: {
  children: ReactNode
}) {
  const [user, setUser] = useState<AuthUser | null>(
    getCurrentUser
  )

  const [isLoading, setIsLoading] = useState(true)
  const [sessionError, setSessionError] = useState(false)
  const [restoreAttempt, setRestoreAttempt] = useState(0)

  const {
    remainingSeconds,
    isBlocked,
    formattedTime,
  } = useRateLimit('refresh')

  useEffect(() => {
    let active = true

    const unsubscribe = subscribeToAuth(setUser)

    refreshSession()
      .then(() => {
        if (active) {
          setUser(getCurrentUser())
          setSessionError(false)
        }
      })
      .catch(() => {
        if (active) {
          setSessionError(true)
        }
      })
      .finally(() => {
        if (active) {
          setIsLoading(false)
        }
      })

    return () => {
      active = false
      unsubscribe()
    }
  }, [restoreAttempt])

  async function login(credentials: LoginRequest) {
    await loginRequest(credentials)
  }

  async function logout() {
    await logoutRequest()
  }

  if (isLoading) {
    return (
      <div
        role="status"
        className="flex min-h-screen flex-col items-center justify-center gap-4 bg-[#0c1118] text-white"
      >
        <div className="h-10 w-10 animate-spin rounded-full border-4 border-white/10 border-t-lime-400" />

        <p className="text-sm text-gray-400">
          Vérification de votre session...
        </p>
      </div>
    )
  }


  if (sessionError) {
    return (
      <div className="flex min-h-screen flex-col items-center justify-center gap-4 bg-[#0c1118] px-4 text-center text-white">
        <div className="w-full max-w-md space-y-4">
          {isBlocked ? (
            <RateLimitNotice
              remainingSeconds={remainingSeconds}
              message="Trop de demandes de renouvellement."
            />
          ) : (
            <p role="alert" className="text-gray-300">
              Impossible de vérifier votre session.
            </p>
          )}

          <button
            type="button"
            disabled={isBlocked}
            onClick={() => {
              if (isBlocked) return

              setIsLoading(true)
              setSessionError(false)
              setRestoreAttempt((attempt) => attempt + 1)
            }}
            className="w-full rounded-xl bg-lime-400 px-5 py-3 font-bold text-black disabled:cursor-not-allowed disabled:opacity-50"
          >
            {isBlocked
              ? `Réessayer dans ${formattedTime}`
              : 'Réessayer'}
          </button>
        </div>
      </div>
    )
  }

  return (
    <AuthContext.Provider
      value={{ user, isLoading, login, logout }}
    >
      {children}
    </AuthContext.Provider>
  )
}
