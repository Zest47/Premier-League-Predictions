
import { useEffect, useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router-dom'
import { UserRoundPen } from 'lucide-react'

import PasswordInput from './PasswordInput'
import RateLimitNotice from './RateLimitNotice'

import {
  changeUsername,
  getUsernameStatus,
  type UsernameStatus,
} from '../services/account'

import { RateLimitError } from '../services/rateLimit'
import { useRateLimit } from '../hooks/useRateLimit'

interface UsernameSettingsProps {
  username: string
}

export default function UsernameSettings({
  username,
}: UsernameSettingsProps) {
  const navigate = useNavigate()

  const [status, setStatus] =
    useState<UsernameStatus | null>(null)

  const [statusLoading, setStatusLoading] = useState(true)
  const [statusError, setStatusError] = useState('')
  const [attempt, setAttempt] = useState(0)

  const [newUsername, setNewUsername] = useState('')
  const [currentPassword, setCurrentPassword] = useState('')

  const [loading, setLoading] = useState(false)
  const [error, setError] = useState('')

  const {
    remainingSeconds,
    isBlocked,
    formattedTime,
  } = useRateLimit('change-username')

  useEffect(() => {
    let active = true

    getUsernameStatus()
      .then((data) => {
        if (active) {
          setStatus(data)
          setStatusError('')
        }
      })
      .catch(() => {
        if (active) {
          setStatusError(
            'Impossible de récupérer le statut du pseudo.'
          )
        }
      })
      .finally(() => {
        if (active) {
          setStatusLoading(false)
        }
      })

    return () => {
      active = false
    }
  }, [username, attempt])

  function refreshStatus() {
    setStatusLoading(true)
    setStatusError('')
    setAttempt((value) => value + 1)
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()

    if (loading || isBlocked || !status?.canChange) {
      return
    }

    setError('')

    const normalizedUsername = newUsername.trim()

    if (!/^[A-Za-z0-9_-]{3,30}$/.test(normalizedUsername)) {
      setError(
        'Le pseudo doit contenir entre 3 et 30 lettres, chiffres, tirets ou underscores.'
      )
      return
    }

    if (normalizedUsername === status.username) {
      setError('Veuillez choisir un nouveau pseudo.')
      return
    }

    if (
      !currentPassword ||
      new TextEncoder().encode(currentPassword).length > 72
    ) {
      setError('Le mot de passe actuel est invalide.')
      return
    }

    setLoading(true)

    try {
      await changeUsername(
        normalizedUsername,
        currentPassword
      )

      navigate('/login', {
        replace: true,
        state: {
          accountSuccess:
            'Votre pseudo a été modifié. Connectez-vous avec votre nouveau pseudo.',
        },
      })
    } catch (exception) {
      if (!(exception instanceof RateLimitError)) {
        setError(
          exception instanceof Error
            ? exception.message
            : 'Impossible de modifier votre pseudo.'
        )
      }

      refreshStatus()
    } finally {
      setCurrentPassword('')
      setLoading(false)
    }
  }

  const nextChange = status?.nextChangeAt
    ? new Date(status.nextChangeAt).toLocaleString('fr-BE', {
        dateStyle: 'long',
        timeStyle: 'short',
      })
    : null

  return (
    <section className="space-y-4 rounded-xl border border-white/10 bg-[#19232e] p-4 sm:p-5">
      <div className="flex items-center gap-2">
        <UserRoundPen
          size={21}
          className="text-lime-400"
        />

        <h2 className="text-lg font-bold">
          Modifier mon pseudo
        </h2>
      </div>

      <p className="text-sm text-gray-400">
        Vous pouvez modifier votre pseudo une fois tous les
        30 jours. Vos pronostics et vos points sont conservés.
      </p>

      {statusLoading && (
        <p role="status" className="text-sm text-gray-400">
          Chargement...
        </p>
      )}

      {statusError && (
        <div className="space-y-2">
          <p role="alert" className="text-sm text-red-400">
            {statusError}
          </p>

          <button
            type="button"
            onClick={refreshStatus}
            className="text-sm text-lime-400 hover:underline"
          >
            Réessayer
          </button>
        </div>
      )}

      {!statusLoading && !statusError && status && (
        <>
          <div className="flex items-center justify-between rounded-lg bg-[#121a24] p-3">
            <div>
              <p className="text-xs text-gray-400">
                Pseudo actuel
              </p>

              <p className="font-semibold">
                {status.username}
              </p>
            </div>

            <span className={
              status.canChange
                ? 'text-xs font-medium text-green-400'
                : 'text-xs font-medium text-orange-400'
            }>
              {status.canChange
                ? 'Disponible'
                : 'Modification verrouillée'}
            </span>
          </div>

          {!status.canChange ? (
            <div className="space-y-2 rounded-lg border border-orange-400/20 bg-orange-400/5 p-3">
              <p className="text-sm text-orange-300">
                Prochain changement autorisé :
              </p>

              <p className="text-sm font-semibold">
                {nextChange ?? 'Indisponible'}
              </p>

              <button
                type="button"
                onClick={refreshStatus}
                className="text-xs text-lime-400 hover:underline"
              >
                Actualiser
              </button>
            </div>
          ) : (
            <form
              onSubmit={handleSubmit}
              className="space-y-3"
            >
              <label className="block space-y-1.5">
                <span className="text-sm font-medium text-gray-300">
                  Nouveau pseudo
                </span>

                <input
                  type="text"
                  value={newUsername}
                  onChange={(event) =>
                    setNewUsername(event.target.value)
                  }
                  autoComplete="off"
                  minLength={3}
                  maxLength={30}
                  required
                  disabled={loading}
                  spellCheck={false}
                  className="w-full rounded-lg border border-white/10 bg-[#121a24] px-3 py-2.5 text-sm text-white outline-none focus:border-lime-400"
                />
              </label>

              <p className="text-xs text-gray-500">
                3 à 30 caractères : lettres, chiffres, _ et -
              </p>

              <PasswordInput
                label="Mot de passe actuel"
                value={currentPassword}
                onChange={setCurrentPassword}
                disabled={loading}
              />

              {error && (
                <p role="alert" className="text-sm text-red-400">
                  {error}
                </p>
              )}

              <RateLimitNotice
                remainingSeconds={remainingSeconds}
                message="Trop de tentatives de changement de pseudo."
              />

              <p className="text-xs text-gray-400">
                Vous devrez vous reconnecter après modification.
              </p>

              <button
                type="submit"
                disabled={loading || isBlocked}
                className="w-full rounded-lg bg-lime-400 px-4 py-2.5 text-sm font-bold text-black transition hover:bg-lime-300 disabled:cursor-not-allowed disabled:opacity-50"
              >
                {isBlocked
                  ? `Réessayer dans ${formattedTime}`
                  : loading
                    ? 'Modification...'
                    : 'Modifier mon pseudo'}
              </button>
            </form>
          )}
        </>
      )}
    </section>
  )
}
