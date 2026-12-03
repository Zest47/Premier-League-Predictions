
import { useState, type FormEvent } from 'react'
import { useNavigate, Link, Navigate, useLocation } from 'react-router-dom'
import { LockKeyhole, LogIn } from 'lucide-react'
import { useRateLimit } from '../hooks/useRateLimit'
import { RateLimitError } from '../services/rateLimit'
import RateLimitNotice from '../components/RateLimitNotice'
import TurnstileWidget from '../components/TurnstileWidget'

import { useAuth } from '../context/useAuth'

export default function Login() {
  const navigate = useNavigate()
  const { login, user } = useAuth()

  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [loading, setLoading] = useState(false)

  const {
  remainingSeconds,
  isBlocked,
  formattedTime,
  } = useRateLimit('login')

  const location = useLocation()

  const accountSuccess =
    typeof location.state?.accountSuccess === 'string'
      ? location.state.accountSuccess
      : null

  const [turnstileToken, setTurnstileToken] =
    useState<string | null>(null)

  const [turnstileAttempt, setTurnstileAttempt] =
    useState(0)

  const turnstileEnabled = Boolean(
    import.meta.env.VITE_TURNSTILE_SITE_KEY?.trim()
  )

  async function handleSubmit(
    event: FormEvent<HTMLFormElement>
  ) {
    event.preventDefault()

    if (
      loading ||
      isBlocked ||
      (turnstileEnabled && !turnstileToken)
    ) {
      return
    }

    setError(null)
    setLoading(true)

    try {
      await login({
        username,
        password,
        turnstileToken: turnstileToken ?? undefined,
      })
      navigate('/')
    } catch (err) {
      if (err instanceof RateLimitError) {
        setError(null)
      } else {
        setError(
          err instanceof Error
            ? err.message
            : 'Une erreur est survenue.'
        )
      }
    } finally {
        setLoading(false)
        setTurnstileToken(null)
        setTurnstileAttempt((value) => value + 1)
      }
  }

  if (user) {
    return <Navigate to="/" replace />
  }

  return (
    <div className="flex min-h-screen items-center justify-center bg-[#0c1118] px-4">
      <div className="w-full max-w-md rounded-3xl border border-white/10 bg-[#19232e] p-8 shadow-2xl">
        <div className="mb-8 text-center">
          <div className="mx-auto mb-5 flex h-16 w-16 items-center justify-center rounded-2xl bg-lime-400 text-black">
            <LockKeyhole size={30} />
          </div>

          <h1 className="text-3xl font-black text-white">
            Connexion
          </h1>

          <p className="mt-3 text-gray-400">
            Connectez-vous à Premier League Predictions.
          </p>
        </div>

        {accountSuccess && (
          <div
            role="status"
            className="mb-4 rounded-lg border border-green-400/30 bg-green-400/10 p-3 text-sm text-green-300"
          >
            {accountSuccess}
          </div>
        )}

        <form onSubmit={handleSubmit} className="space-y-5">
          <div>
            <label
              htmlFor="username"
              className="mb-2 block text-sm font-semibold text-gray-300"
            >
              Identifiant
            </label>

            <input
              id="username"
              type="text"
              autoComplete="username"
              required
              value={username}
              onChange={(event) => setUsername(event.target.value)}
              className="w-full rounded-xl border border-white/10 bg-[#121a24] px-4 py-3 text-white outline-none focus:border-lime-400"
              placeholder="Votre identifiant"
            />
          </div>

          <div>
            <label
              htmlFor="password"
              className="mb-2 block text-sm font-semibold text-gray-300"
            >
              Mot de passe
            </label>

            <input
              id="password"
              type="password"
              autoComplete="current-password"
              required
              value={password}
              onChange={(event) => setPassword(event.target.value)}
              className="w-full rounded-xl border border-white/10 bg-[#121a24] px-4 py-3 text-white outline-none focus:border-lime-400"
              placeholder="Votre mot de passe"
            />
            <div className="flex justify-end">
              <Link
                to="/forgot-password"
                className="text-sm font-medium text-lime-400 hover:underline"
              >
                Mot de passe oublié ?
              </Link>
            </div>

          </div>
          <TurnstileWidget
            key={turnstileAttempt}
            action="login"
            onToken={setTurnstileToken}
          />

          {isBlocked && (
            <RateLimitNotice
              remainingSeconds={remainingSeconds}
              message="Trop de tentatives de connexion."
            />
          )}

          {error && !isBlocked && (
            <div
              role="alert"
              className="rounded-xl border border-red-500/30 bg-red-500/10 p-4 text-sm text-red-300"
            >
              {error}
            </div>
          )}

          <button
            type="submit"
            disabled={
              loading ||
              isBlocked ||
              (turnstileEnabled && !turnstileToken)
            }
            className="flex w-full items-center justify-center gap-2 rounded-xl bg-lime-400 px-5 py-3 font-bold text-black hover:bg-lime-300 disabled:cursor-not-allowed disabled:opacity-50"
          >
            <LogIn size={19} />

            {isBlocked
              ? `Réessayer dans ${formattedTime}`
              : loading
                ? 'Connexion...'
                : 'Se connecter'}
          </button>
        </form>

        <div className="mt-6 text-center text-sm text-gray-400">
          Pas encore de compte ?{' '}
          <Link
            to="/register"
            className="font-semibold text-lime-400 hover:text-lime-300"
          >
            Créer un compte
          </Link>
        </div>

        <div className="mt-6 text-center">
          <Link
            to="/"
            className="text-sm text-gray-400 hover:text-lime-400"
          >
            Retour au Dashboard
          </Link>
        </div>
      </div>
    </div>
  )
}
