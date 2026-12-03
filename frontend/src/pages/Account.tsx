
import { useEffect, useState, type FormEvent } from 'react'
import { Navigate } from 'react-router-dom'

import {
  CircleUserRound,
  Mail,
  ShieldCheck,
} from 'lucide-react'

import { useAuth } from '../context/useAuth'
import TurnstileWidget from '../components/TurnstileWidget'
import RateLimitNotice from '../components/RateLimitNotice'

import {
  getEmailStatus,
  requestEmailVerification,
  type EmailStatus,
} from '../services/account'

import { RateLimitError } from '../services/rateLimit'
import { useRateLimit } from '../hooks/useRateLimit'

export default function Account() {
  const { user } = useAuth()

  const [status, setStatus] = useState<EmailStatus | null>(null)
  const [statusError, setStatusError] = useState('')
  const [statusLoading, setStatusLoading] = useState(true)
  const [statusAttempt, setStatusAttempt] = useState(0)

  const [password, setPassword] = useState('')
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState('')
  const [success, setSuccess] = useState('')

  const [turnstileToken, setTurnstileToken] =
    useState<string | null>(null)

  const [turnstileAttempt, setTurnstileAttempt] =
    useState(0)

  const turnstileEnabled = Boolean(
    import.meta.env.VITE_TURNSTILE_SITE_KEY?.trim()
  )

  const { isBlocked, remainingSeconds, formattedTime } =
    useRateLimit('request-email-verification')

  useEffect(() => {
    if (!user) return

    let active = true

    getEmailStatus()
      .then(data => {
        if (active) {
          setStatus(data)
          setStatusError('')
        }
      })
      .catch(err => {
        if (active) {
          setStatusError(
            err instanceof Error
              ? err.message
              : 'Impossible de récupérer votre statut email.'
          )
        }
      })
      .finally(() => {
        if (active) setStatusLoading(false)
      })

    return () => {
      active = false
    }
  }, [user, statusAttempt])

  function refreshStatus() {
    setStatusLoading(true)
    setStatusError('')
    setStatusAttempt(value => value + 1)
  }

  async function handleVerification(event: FormEvent) {
    event.preventDefault()

    if (
      !user ||
      !status ||
      status.emailVerified ||
      !status.verificationEnabled ||
      loading ||
      isBlocked ||
      (turnstileEnabled && !turnstileToken)
    ) return

    setError('')
    setSuccess('')

    if (new TextEncoder().encode(password).length > 72) {
      setError('Mot de passe actuel incorrect.')
      return
    }

    setLoading(true)

    try {
      const response = await requestEmailVerification(
        password,
        turnstileToken ?? undefined
      )

      setSuccess(response.message)
    } catch (err) {
      if (!(err instanceof RateLimitError)) {
        setError(
          err instanceof Error
            ? err.message
            : 'Impossible de demander la vérification.'
        )
      }
    } finally {
      setLoading(false)
      setPassword('')
      setTurnstileToken(null)
      setTurnstileAttempt(value => value + 1)
    }
  }

  if (!user) {
    return <Navigate to="/login" replace />
  }

  return (
    <div className="mx-auto max-w-3xl space-y-6">

      <header className="flex items-center gap-4">
        <CircleUserRound
          size={44}
          className="text-lime-400"
        />

        <div>
          <h1 className="text-3xl font-black">
            Mon compte
          </h1>

          <p className="text-sm text-gray-400">
            Gérez votre profil et votre sécurité.
          </p>
        </div>
      </header>

      <section className="space-y-4 rounded-2xl border border-white/10 bg-[#19232e] p-6">

        <h2 className="text-lg font-bold">
          Informations personnelles
        </h2>

        <div className="flex justify-between border-t border-white/10 pt-4">
          <span className="text-gray-400">
            Nom d'utilisateur
          </span>

          <span className="font-semibold">
            {user.username}
          </span>
        </div>

        <div className="flex justify-between">
          <span className="text-gray-400">Rôle</span>
          <span>{user.role}</span>
        </div>

      </section>

      <section className="space-y-5 rounded-2xl border border-white/10 bg-[#19232e] p-6">

        <div className="flex items-center gap-3">
          <Mail size={22} className="text-lime-400" />

          <h2 className="text-lg font-bold">
            Adresse email
          </h2>
        </div>

        {statusLoading ? (
          <p role="status" className="text-sm text-gray-400">
            Chargement...
          </p>
        ) : statusError ? (
          <p role="alert" className="text-sm text-red-400">
            {statusError}
          </p>
        ) : status && (
          <>
            <div className="flex flex-wrap items-center justify-between gap-3">
              <span className="break-all">
                {status.email}
              </span>

              <span
                className={`rounded-full px-3 py-1 text-xs font-semibold ${
                  status.emailVerified
                    ? 'bg-lime-400/10 text-lime-400'
                    : 'bg-amber-400/10 text-amber-400'
                }`}
              >
                {status.emailVerified
                  ? 'Vérifiée'
                  : 'Non vérifiée'}
              </span>
            </div>

            {status.emailVerified ? (
              <div className="rounded-xl bg-lime-400/10 p-4 text-sm text-lime-300">
                Votre adresse email est confirmée.
              </div>
            ) : !status.verificationEnabled ? (
              <p className="text-sm text-gray-400">
                La vérification email est temporairement
                indisponible.
              </p>
            ) : (
              <>
                <div className="rounded-xl border border-amber-400/20 bg-amber-400/10 p-4 text-sm text-amber-300">
                  Vérifiez votre adresse email pour pouvoir
                  récupérer votre compte en cas d'oubli
                  du mot de passe.
                </div>

                <form
                  onSubmit={handleVerification}
                  className="space-y-4"
                >
                  <div>
                    <label
                      htmlFor="current-password"
                      className="mb-2 block text-sm text-gray-300"
                    >
                      Mot de passe actuel
                    </label>

                    <input
                      id="current-password"
                      type="password"
                      autoComplete="current-password"
                      required
                      maxLength={72}
                      value={password}
                      onChange={event => setPassword(event.target.value)}
                      className="w-full rounded-xl border border-white/10 bg-[#121a24] px-4 py-3 outline-none focus:border-lime-400"
                    />
                  </div>

                  {turnstileEnabled && (
                    <TurnstileWidget
                      key={turnstileAttempt}
                      action="verify-email"
                      onToken={setTurnstileToken}
                    />
                  )}

                  {isBlocked && (
                    <RateLimitNotice
                      remainingSeconds={remainingSeconds}
                      message="Trop de demandes de vérification."
                    />
                  )}

                  {error && (
                    <p role="alert" className="text-sm text-red-400">
                      {error}
                    </p>
                  )}

                  {success && (
                    <p role="status" className="text-sm text-lime-400">
                      {success}
                    </p>
                  )}

                  <button
                    type="submit"
                    disabled={
                      loading ||
                      isBlocked ||
                      (turnstileEnabled && !turnstileToken)
                    }
                    className="w-full rounded-xl bg-lime-400 px-4 py-3 font-bold text-black hover:bg-lime-300 disabled:cursor-not-allowed disabled:opacity-50"
                  >
                    {loading
                      ? 'Envoi en cours...'
                      : isBlocked
                        ? `Réessayer dans ${formattedTime}`
                        : 'Envoyer un email de vérification'}
                  </button>

                </form>
              </>
            )}
          </>
        )}

        <button
          type="button"
          disabled={statusLoading || loading}
          onClick={refreshStatus}
          className="text-sm text-lime-400 hover:underline disabled:opacity-50"
        >
          Actualiser le statut
        </button>

      </section>

      <section className="space-y-3 rounded-2xl border border-white/10 bg-[#19232e] p-6">

        <div className="flex items-center gap-3">
          <ShieldCheck size={22} className="text-lime-400" />

          <h2 className="text-lg font-bold">
            Sécurité du compte
          </h2>
        </div>

        <p className="text-sm text-gray-400">
          La vérification email protège la récupération
          de votre compte.
        </p>

      </section>

    </div>
  )
}
