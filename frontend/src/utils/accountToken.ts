
export function readAccountToken(): string {
  const fragment = window.location.hash.slice(1)

  const params = new URLSearchParams(fragment)
  const token = params.get('token') ?? ''

  return /^[A-Za-z0-9_-]{43}$/.test(token)
    ? token
    : ''
}

export function clearAccountTokenFromUrl(): void {
  if (!window.location.hash) return

  window.history.replaceState(
    window.history.state,
    '',
    window.location.pathname + window.location.search
  )
}
