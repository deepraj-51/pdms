export function parseApiBaseUrl(value: string) {
  const url = new URL(value)
  if (!['http:', 'https:'].includes(url.protocol) || url.username || url.password ||
      url.search || url.hash || !url.pathname.replace(/\/+$/, '').endsWith('/api/v1')) {
    throw new Error('Expected a public HTTP(S) API URL ending in /api/v1')
  }
  return url.href.replace(/\/+$/, '')
}

export const apiBaseUrl = parseApiBaseUrl(
  import.meta.env.VITE_API_BASE_URL ?? 'http://localhost:8080/api/v1',
)
