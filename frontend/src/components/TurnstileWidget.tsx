import { useEffect, useRef, useState } from 'react'

type TurnstileAction =
  | 'login'
  | 'register'
  | 'forgot-password'
  | 'verify-email'


type TurnstileOptions = {
  sitekey: string
  action: TurnstileAction
  theme: 'dark'
  size: 'flexible'
  callback: (token: string) => void
  'expired-callback': () => void
  'error-callback': () => void
  'timeout-callback': () => void
}

type TurnstileApi = {
  render: (
    container: HTMLElement,
    options: TurnstileOptions
  ) => string
  remove: (widgetId: string) => void
}

type TurnstileWindow = Window & {
  turnstile?: TurnstileApi
}

const SITE_KEY =
  import.meta.env.VITE_TURNSTILE_SITE_KEY?.trim() ?? ''

let scriptPromise: Promise<TurnstileApi> | null = null

function loadTurnstile(): Promise<TurnstileApi> {
  const target = window as TurnstileWindow

  if (target.turnstile) {
    return Promise.resolve(target.turnstile)
  }

  if (scriptPromise) {
    return scriptPromise
  }

  scriptPromise = new Promise<TurnstileApi>(
    (resolve, reject) => {
      const script = document.createElement('script')

      script.src =
        'https://challenges.cloudflare.com/turnstile/v0/api.js?render=explicit'

      script.async = true

      const timeout = window.setTimeout(() => {
        script.remove()
        reject(new Error('Turnstile timeout'))
      }, 15000)

      script.onload = () => {
        window.clearTimeout(timeout)

        if (target.turnstile) {
          resolve(target.turnstile)
        } else {
          script.remove()
          reject(new Error('Turnstile unavailable'))
        }
      }

      script.onerror = () => {
        window.clearTimeout(timeout)
        script.remove()
        reject(new Error('Turnstile loading failed'))
      }

      document.head.appendChild(script)
    }
  ).catch((error: unknown) => {
    scriptPromise = null
    throw error
  })

  return scriptPromise
}

type Props = {
  action: TurnstileAction
  onToken: (token: string | null) => void
}

export default function TurnstileWidget({
  action,
  onToken,
}: Props) {
  const containerRef = useRef<HTMLDivElement>(null)
  const [failed, setFailed] = useState(false)
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    if (!SITE_KEY) return

    let active = true
    let widgetId: string | null = null
    let api: TurnstileApi | null = null

    onToken(null)

    loadTurnstile()
      .then((turnstile) => {
        if (!active || !containerRef.current) return

        api = turnstile

        widgetId = turnstile.render(
          containerRef.current,
          {
            sitekey: SITE_KEY,
            action,
            theme: 'dark',
            size: 'flexible',

            callback: (token) => {
              if (active) {
                setFailed(false)
                onToken(token)
              }
            },

            'expired-callback': () => {
              if (active) {
                onToken(null)
              }
            },

            'error-callback': () => {
              if (active) {
                onToken(null)
                setFailed(true)
              }
            },

            'timeout-callback': () => {
              if (active) {
                onToken(null)
                setFailed(true)
              }
            },
          }
        )
      })
      .catch(() => {
        if (active) {
          onToken(null)
          setFailed(true)
        }
      })

    return () => {
      active = false

      if (api && widgetId !== null) {
        api.remove(widgetId)
      }
    }
  }, [action, onToken, attempt])

  if (!SITE_KEY) return null

  return (
    <div className="space-y-2">
      <div
        ref={containerRef}
        className="flex min-h-[65px] justify-center"
      />

      {failed && (
        <div role="alert" className="text-sm text-red-300">
          Vérification de sécurité indisponible.

          <button
            type="button"
            onClick={() => {
              setFailed(false)
              onToken(null)
              setAttempt((value) => value + 1)
            }}
            className="ml-2 font-semibold text-lime-400"
          >
            Réessayer
          </button>
        </div>
      )}
    </div>
  )
}