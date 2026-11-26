
import { useEffect, useState, type ReactNode } from 'react'

import type { AuthUser, LoginRequest } from '../types/api'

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
        <p role="alert" className="text-gray-300">
          Impossible de vérifier votre session.
        </p>

        <button
          type="button"
          onClick={() => {
            setIsLoading(true)
            setSessionError(false)
            setRestoreAttempt((attempt) => attempt + 1)
          }}
          className="rounded-xl bg-lime-400 px-5 py-3 font-bold text-black"
        >
          Réessayer
        </button>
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
