export type Mode = 'login' | 'forgot' | 'setup' | 'reset' | 'change'

export function readEntry(): { mode: Mode; token: string } {
  const { pathname, hash } = window.location
  const params = new URLSearchParams(hash.slice(1))
  const token = params.get('token') ?? ''
  if (params.has('token')) window.history.replaceState(null, '', pathname)
  const mode = pathname === '/setup-password' ? 'setup'
    : pathname === '/reset-password' ? 'reset'
    : pathname === '/forgot-password' ? 'forgot' : 'login'
  return { mode, token: mode === 'setup' || mode === 'reset' ? token : '' }
}

export function validatePassword(value: string) {
  if (!value.trim() || Array.from(value).length < 12) return 'Use at least 12 characters.'
  if (new TextEncoder().encode(value).length > 72) return 'Use at most 72 UTF-8 bytes.'
  return true
}
