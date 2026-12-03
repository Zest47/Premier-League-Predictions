
import { useEffect, useState, type FormEvent } from 'react'
import { Link } from 'react-router-dom'

import AccountFormLayout from '../components/AccountFormLayout'
import RateLimitNotice from '../components/RateLimitNotice'

import { resetPassword } from '../services/account'
import { RateLimitError } from '../services/rateLimit'
import { useRateLimit } from '../hooks/useRateLimit'

import {
  readAccountToken,
  clearAccountTokenFromUrl,
} from '../utils/accountToken'

export default function ResetPassword() {
  const [token, setToken] = useState(readAccountToken)

  const [password, setPassword] = useState('')
  const [confirmation, setConfirmation] = useState('')
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState('')
  const [success, setSuccess] = useState(false)

  const { isBlocked, remainingSeconds, formattedTime } =
    useRateLimit('reset-password')

  useEffect(() => {
    clearAccountTokenFromUrl()
  }, [])

  async function handleSubmit(event: FormEvent) {
    event.preventDefault()

    if (!token || loading || isBlocked || success) return

    setError('')

    if (password.length < 8 || !password.trim()) {
      setError('Le mot de passe doit contenir au moins 8 caractères.')
      return
    }

    if (new TextEncoder().encode(password).length > 72) {
      setError('Le mot de passe dépasse la longueur maximale autorisée.')
      return
    }

    if (password !== confirmation) {
      setError('Les mots de passe ne correspondent pas.')
      return
    }

    setLoading(true)

    try {
      await resetPassword(token, password)

      setSuccess(true)
      setToken('')
      setPassword('')
      setConfirmation('')
    } catch (err) {
      if (!(err instanceof RateLimitError)) {
        setError(
          err instanceof Error
            ? err.message
            : 'Impossible de réinitialiser votre mot de passe.'
        )
      }
    } finally {
      setLoading(false)
    }
  }

  return (
    <AccountFormLayout
      title="Nouveau mot de passe"
      description="Choisissez un nouveau mot de passe sécurisé."
    >
      {success ? (
        <div
          role="status"
          className="space-y-3 rounded-xl border border-lime-400/20 bg-lime-400/10 p-4 text-sm text-lime-300"
        >
          <p className="font-bold">
            Mot de passe réinitialisé !
          </p>

          <p>
            Vos sessions de renouvellement ont été révoquées.
            Vous pouvez vous reconnecter avec votre nouveau
            mot de passe.
          </p>
        </div>
      ) : !token ? (
        <div className="space-y-4">
          <p role="alert" className="text-sm text-red-400">
            Ce lien est invalide ou incomplet.
          </p>

          <Link
            to="/forgot-password"
            className="block rounded-xl bg-lime-400 px-4 py-3 text-center font-bold text-black"
          >
            Demander un nouveau lien
          </Link>
        </div>
      ) : (
        <form onSubmit={handleSubmit} className="space-y-5">

          <div>
            <label
              htmlFor="new-password"
              className="mb-2 block text-sm text-gray-300"
            >
              Nouveau mot de passe
            </label>

            <input
              id="new-password"
              type="password"
              autoComplete="new-password"
              required
              minLength={8}
              maxLength={72}
              value={password}
              onChange={event => setPassword(event.target.value)}
              className="w-full rounded-xl border border-white/10 bg-[#121a24] px-4 py-3 outline-none focus:border-lime-400"
            />
          </div>

          <div>
            <label
              htmlFor="confirmation"
              className="mb-2 block text-sm text-gray-300"
            >
              Confirmer le mot de passe
            </label>

            <input
              id="confirmation"
              type="password"
              autoComplete="new-password"
              required
              maxLength={72}
              value={confirmation}
              onChange={event => setConfirmation(event.target.value)}
              className="w-full rounded-xl border border-white/10 bg-[#121a24] px-4 py-3 outline-none focus:border-lime-400"
            />
          </div>

          <p className="text-xs text-gray-400">
            8 caractères minimum, 72 octets maximum.
          </p>

          {isBlocked && (
            <RateLimitNotice
              remainingSeconds={remainingSeconds}
              message="Trop de tentatives de réinitialisation."
            />
          )}

          {error && (
            <div className="space-y-2">
              <p role="alert" className="text-sm text-red-400">
                {error}
              </p>

              <Link
                to="/forgot-password"
                className="text-sm text-lime-400 hover:underline"
              >
                Demander un nouveau lien
              </Link>
            </div>
          )}

          <button
            type="submit"
            disabled={loading || isBlocked}
            className="w-full rounded-xl bg-lime-400 px-4 py-3 font-bold text-black hover:bg-lime-300 disabled:cursor-not-allowed disabled:opacity-50"
          >
            {loading
              ? 'Réinitialisation...'
              : isBlocked
                ? `Réessayer dans ${formattedTime}`
                : 'Réinitialiser le mot de passe'}
          </button>
        </form>
      )}
    </AccountFormLayout>
  )
}
