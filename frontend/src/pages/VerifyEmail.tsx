
import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'

import AccountFormLayout from '../components/AccountFormLayout'
import RateLimitNotice from '../components/RateLimitNotice'

import { verifyEmail } from '../services/account'
import { RateLimitError } from '../services/rateLimit'
import { useRateLimit } from '../hooks/useRateLimit'

import {
  readAccountToken,
  clearAccountTokenFromUrl,
} from '../utils/accountToken'

export default function VerifyEmail() {
  const [token, setToken] = useState(readAccountToken)
  const [loading, setLoading] = useState(false)
  const [success, setSuccess] = useState(false)
  const [error, setError] = useState('')

  const { isBlocked, remainingSeconds, formattedTime } =
    useRateLimit('verify-email')

  useEffect(() => {
    clearAccountTokenFromUrl()
  }, [])

  async function handleVerify() {
    if (!token || loading || isBlocked || success) return

    setLoading(true)
    setError('')

    try {
      await verifyEmail(token)

      setSuccess(true)
      setToken('')
    } catch (err) {
      if (!(err instanceof RateLimitError)) {
        setError(
          err instanceof Error
            ? err.message
            : 'Impossible de vérifier votre adresse email.'
        )
      }
    } finally {
      setLoading(false)
    }
  }

  return (
    <AccountFormLayout
      title="Vérification email"
      description="Confirmez votre adresse email pour sécuriser votre compte."
    >
      {success ? (
        <div
          role="status"
          className="space-y-3 rounded-xl border border-lime-400/20 bg-lime-400/10 p-4 text-sm text-lime-300"
        >
          <p className="font-bold">
            Adresse email vérifiée !
          </p>

          <p>
            Votre compte pourra désormais utiliser la
            récupération du mot de passe lorsque celle-ci
            sera disponible.
          </p>

          <Link
            to="/account"
            className="font-semibold hover:underline"
          >
            Accéder à mon compte
          </Link>
        </div>
      ) : !token ? (
        <div className="space-y-4">
          <p role="alert" className="text-sm text-red-400">
            Ce lien est invalide ou incomplet.
          </p>

          <Link
            to="/account"
            className="text-sm text-lime-400 hover:underline"
          >
            Demander un nouveau lien depuis mon compte
          </Link>
        </div>
      ) : (
        <div className="space-y-5">

          {isBlocked && (
            <RateLimitNotice
              remainingSeconds={remainingSeconds}
              message="Trop de tentatives de vérification."
            />
          )}

          {error && (
            <p role="alert" className="text-sm text-red-400">
              {error}
            </p>
          )}

          <button
            type="button"
            onClick={handleVerify}
            disabled={loading || isBlocked}
            className="w-full rounded-xl bg-lime-400 px-4 py-3 font-bold text-black hover:bg-lime-300 disabled:cursor-not-allowed disabled:opacity-50"
          >
            {loading
              ? 'Vérification...'
              : isBlocked
                ? `Réessayer dans ${formattedTime}`
                : 'Confirmer mon adresse email'}
          </button>

        </div>
      )}
    </AccountFormLayout>
  )
}
