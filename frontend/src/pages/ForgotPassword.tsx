
import { useState, type FormEvent } from 'react'

import AccountFormLayout from '../components/AccountFormLayout'
import TurnstileWidget from '../components/TurnstileWidget'
import RateLimitNotice from '../components/RateLimitNotice'

import { forgotPassword } from '../services/account'
import { RateLimitError } from '../services/rateLimit'
import { useRateLimit } from '../hooks/useRateLimit'

export default function ForgotPassword() {
  const [email, setEmail] = useState('')
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState('')
  const [success, setSuccess] = useState(false)

  const [turnstileToken, setTurnstileToken] =
    useState<string | null>(null)

  const [turnstileAttempt, setTurnstileAttempt] =
    useState(0)

  const turnstileEnabled = Boolean(
    import.meta.env.VITE_TURNSTILE_SITE_KEY?.trim()
  )

  const { isBlocked, remainingSeconds, formattedTime } =
    useRateLimit('forgot-password')

  async function handleSubmit(event: FormEvent) {
    event.preventDefault()

    if (
      loading ||
      isBlocked ||
      success ||
      (turnstileEnabled && !turnstileToken)
    ) return

    setLoading(true)
    setError('')

    try {
      await forgotPassword(
        email.trim(),
        turnstileToken ?? undefined
      )

      setSuccess(true)
      setEmail('')
    } catch (err) {
      if (!(err instanceof RateLimitError)) {
        setError(
          err instanceof Error
            ? err.message
            : 'Impossible de traiter votre demande.'
        )
      }
    } finally {
      setLoading(false)
      setTurnstileToken(null)
      setTurnstileAttempt(value => value + 1)
    }
  }

  return (
    <AccountFormLayout
      title="Mot de passe oublié"
      description="Saisissez l'adresse email associée à votre compte."
    >
      {success ? (
        <div
          role="status"
          className="space-y-3 rounded-xl border border-lime-400/20 bg-lime-400/10 p-4 text-sm text-lime-300"
        >
          <p className="font-semibold">
            Demande enregistrée
          </p>

          <p>
            Si votre compte est éligible, un email
            contenant un lien de réinitialisation
            vous sera envoyé.
          </p>

          <p>
            Pensez à vérifier vos courriers indésirables.
          </p>

          <p>Le lien est valable 15 minutes.</p>
        </div>
      ) : (
        <form onSubmit={handleSubmit} className="space-y-5">

          <div>
            <label
              htmlFor="email"
              className="mb-2 block text-sm text-gray-300"
            >
              Adresse email
            </label>

            <input
              id="email"
              type="email"
              autoComplete="email"
              maxLength={255}
              required
              value={email}
              onChange={event => setEmail(event.target.value)}
              className="w-full rounded-xl border border-white/10 bg-[#121a24] px-4 py-3 outline-none focus:border-lime-400"
            />
          </div>

          {turnstileEnabled && (
            <TurnstileWidget
              key={turnstileAttempt}
              action="forgot-password"
              onToken={setTurnstileToken}
            />
          )}

          {isBlocked && (
            <RateLimitNotice
              remainingSeconds={remainingSeconds}
              message="Trop de demandes de récupération."
            />
          )}

          {error && (
            <p role="alert" className="text-sm text-red-400">
              {error}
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
                : 'Envoyer le lien'}
          </button>

        </form>
      )}
    </AccountFormLayout>
  )
}
