
import { useEffect, useState } from 'react'

import {
  getRemainingSeconds,
  formatRemainingTime,
  subscribeToRateLimits,
  type RateLimitAction,
} from '../services/rateLimit'

export function useRateLimit(action: RateLimitAction) {
  const [remainingSeconds, setRemainingSeconds] = useState(
    () => getRemainingSeconds(action)
  )

  useEffect(() => {
    function update() {
      setRemainingSeconds(getRemainingSeconds(action))
    }

    const unsubscribe = subscribeToRateLimits(update)

    const interval = window.setInterval(update, 250)

    window.addEventListener('focus', update)
    document.addEventListener('visibilitychange', update)

    update()

    return () => {
      unsubscribe()
      window.clearInterval(interval)

      window.removeEventListener('focus', update)
      document.removeEventListener('visibilitychange', update)
    }
  }, [action])

  return {
    remainingSeconds,
    isBlocked: remainingSeconds > 0,
    formattedTime: formatRemainingTime(remainingSeconds),
  }
}
