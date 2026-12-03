
import { useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router-dom'
import { LockKeyhole } from 'lucide-react'

import PasswordInput from './PasswordInput'
import RateLimitNotice from './RateLimitNotice'

import { changePassword } from '../services/account'
import { RateLimitError } from '../services/rateLimit'
import { useRateLimit } from '../hooks/useRateLimit'

export default function PasswordSettings() {
  const navigate = useNavigate()

  const [currentPassword, setCurrentPassword] = useState('')
  const [newPassword, setNewPassword] = useState('')
  const [confirmation, setConfirmation] = useState('')

  const [loading, setLoading] = useState(false)
  const [error, setError] = useState('')

  const {
    remainingSeconds,
    isBlocked,
    formattedTime,
  } = useRateLimit('change-password')

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()

    if (loading || isBlocked) {
      return
    }

    setError('')

    const encoder = new TextEncoder()

    if (
      !currentPassword ||
      encoder.encode(currentPassword).length > 72
    ) {
      setError('Le mot de passe actuel est invalide.')
      return
    }

    if (
      newPassword.length < 8 ||
      !newPassword.trim()
    ) {
      setError(
        'Le nouveau mot de passe doit contenir au moins 8 caractères.'
      )
      return
    }

    if (encoder.encode(newPassword).length > 72) {
      setError('Le nouveau mot de passe est trop long.')
      return
    }

    if (newPassword !== confirmation) {
      setError('Les mots de passe ne correspondent pas.')
      return
    }

    if (currentPassword === newPassword) {
      setError(
        'Le nouveau mot de passe doit être différent du mot de passe actuel.'
      )
      return
    }

    setLoading(true)

    try {
      await changePassword(
        currentPassword,
        newPassword
      )

      navigate('/login', {
        replace: true,
        state: {
          accountSuccess:
            'Votre mot de passe a été modifié. Veuillez vous reconnecter.',
        },
      })
    } catch (exception) {
      if (!(exception instanceof RateLimitError)) {
        setError(
          exception instanceof Error
            ? exception.message
            : 'Impossible de modifier votre mot de passe.'
        )
      }
    } finally {
      setCurrentPassword('')
      setNewPassword('')
      setConfirmation('')
      setLoading(false)
    }
  }

  return (
    <section className="space-y-4 rounded-xl border border-white/10 bg-[#19232e] p-4 sm:p-5">
      <div className="flex items-center gap-2">
        <LockKeyhole
          size={21}
          className="text-lime-400"
        />

        <h2 className="text-lg font-bold">
          Modifier mon mot de passe
        </h2>
      </div>

      <p className="text-sm text-gray-400">
        Choisissez un mot de passe différent de votre mot
        de passe actuel.
      </p>

      <form
        onSubmit={handleSubmit}
        className="space-y-3"
      >
        <PasswordInput
          label="Mot de passe actuel"
          value={currentPassword}
          onChange={setCurrentPassword}
          disabled={loading}
        />

        <PasswordInput
          label="Nouveau mot de passe"
          value={newPassword}
          onChange={setNewPassword}
          autoComplete="new-password"
          minLength={8}
          disabled={loading}
        />

        <PasswordInput
          label="Confirmer le nouveau mot de passe"
          value={confirmation}
          onChange={setConfirmation}
          autoComplete="new-password"
          minLength={8}
          disabled={loading}
        />

        <p className="text-xs text-gray-400">
          Au moins 8 caractères et 72 octets maximum.
        </p>

        {error && (
          <p role="alert" className="text-sm text-red-400">
            {error}
          </p>
        )}

        <RateLimitNotice
          remainingSeconds={remainingSeconds}
          message="Trop de tentatives de changement de mot de passe."
        />

        <div className="rounded-lg border border-orange-400/20 bg-orange-400/5 p-3">
          <p className="text-xs text-orange-300">
            Vos sessions seront révoquées. Vous devrez
            vous reconnecter après modification.
          </p>
        </div>

        <button
          type="submit"
          disabled={loading || isBlocked}
          className="w-full rounded-lg bg-lime-400 px-4 py-2.5 text-sm font-bold text-black transition hover:bg-lime-300 disabled:cursor-not-allowed disabled:opacity-50"
        >
          {isBlocked
            ? `Réessayer dans ${formattedTime}`
            : loading
              ? 'Modification...'
              : 'Modifier mon mot de passe'}
        </button>
      </form>
    </section>
  )
}
