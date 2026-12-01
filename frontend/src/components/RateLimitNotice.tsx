
import { Clock, ShieldAlert } from 'lucide-react'
import { formatRemainingTime } from '../services/rateLimit'

interface RateLimitNoticeProps {
  remainingSeconds: number
  message?: string
}

export default function RateLimitNotice({
  remainingSeconds,
  message = 'Trop de tentatives.',
}: RateLimitNoticeProps) {
  if (remainingSeconds <= 0) {
    return null
  }

  return (
    <div
      role="status"
      className="rounded-xl border border-amber-500/30 bg-amber-500/10 p-4"
    >
      <div className="flex items-center gap-2 text-amber-300">
        <ShieldAlert size={20} />

        <span className="text-sm font-bold">
          {message}
        </span>
      </div>

      <p className="mt-2 text-sm text-gray-300">
        Veuillez patienter avant de réessayer.
      </p>

      <div className="mt-4 flex items-center justify-center gap-3">
        <Clock size={23} className="text-amber-400" />

        <span
          role="timer"
          aria-live="off"
          className="font-mono text-3xl font-black tabular-nums text-amber-300"
        >
          {formatRemainingTime(remainingSeconds)}
        </span>
      </div>

      <p className="mt-3 text-center text-xs text-gray-400">
        Vous pourrez réessayer automatiquement à la fin du délai.
      </p>
    </div>
  )
}
