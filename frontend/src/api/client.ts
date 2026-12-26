import axios from 'axios'
import { apiBaseUrl } from './config'
import { checkExpiry, endSession, useSession } from '@/stores/session'

const options = { baseURL: apiBaseUrl, timeout: 15000 }
export const publicApi = axios.create(options)
export const api = axios.create(options)

// Keep public password requests separate from authenticated calls.
api.interceptors.request.use(config => {
  checkExpiry()
  const { session } = useSession.getState()
  if (!session) throw new Error('Sign in required')
  const url = new URL(api.getUri(config))
  if (url.origin !== new URL(apiBaseUrl).origin || !url.href.startsWith(apiBaseUrl + '/')) {
    throw new Error('Invalid API destination')
  }
  config.headers.set('Authorization', 'Bearer ' + session.token)
  return config
})

api.interceptors.response.use(response => response, (error: unknown) => {
  if (axios.isAxiosError(error)) {
    const { session } = useSession.getState()
    const status = error.response?.status
    const path = error.config?.url
    // A late failure from a previous login must not clear a newer session.
    const sameSession = session && error.config?.headers.Authorization === 'Bearer ' + session.token
    if (sameSession && status === 401 && path !== '/auth/change-password') {
      endSession('Your session is no longer valid. Sign in again.')
    }
    if (sameSession && status === 403 && path === '/users/me') {
      endSession('Account access is unavailable. Contact the placement office.')
    }
  }
  return Promise.reject(error)
})

export function errorMessage(error: unknown, fallback: string) {
  if (!axios.isAxiosError(error)) return fallback
  const response = error.response
  if (!response) return 'Cannot reach the placement server. Check your connection and try again.'
  if (response.status === 429) {
    const seconds = Number(response.headers['retry-after'])
    return seconds > 0 ? `Too many attempts. Try again in ${seconds} seconds.` : 'Too many attempts. Please wait before retrying.'
  }
  if (response.status >= 500) return 'The placement service is unavailable. Please try again later.'
  if (response.status === 403) return 'Access denied. Contact the placement office.'
  return fallback
}
