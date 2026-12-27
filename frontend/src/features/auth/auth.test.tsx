import { act, cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { afterEach, expect, test, vi } from 'vitest'
import { AxiosError, AxiosHeaders, type AxiosAdapter, type InternalAxiosRequestConfig } from 'axios'
import { api, publicApi, errorMessage } from '@/api/client'
import { endSession, queryClient, useSession } from '@/stores/session'
import { MemoryRouter } from 'react-router'
import { AppRoutes } from '@/routes/AppRoutes'
import { readEntry, validatePassword } from './entry'
import { signIn, changePassword, requestReset, setPassword } from './service'

// Keep authentication requests isolated from the dashboard's student data queries.
vi.mock('@/features/student-portal/Dashboard', () => ({ default: () => <h1>Student portal</h1> }))

const account = { id: 7, email: 'person@example.invalid', role: 'STUDENT' as const, active: true, profileConfigured: true }
const credentials = { tokenType: 'Bearer', accessToken: crypto.randomUUID(), expiresIn: 900 }
const password = crypto.randomUUID()
const original = api.defaults.adapter
const start = () => render(<MemoryRouter><AppRoutes initial={{ mode: 'login', token: '' }} /></MemoryRouter>)
const session = { account, token: credentials.accessToken, expiresAt: Date.now() + 900000 }

function mockApi(handler: (config: InternalAxiosRequestConfig) => unknown) {
  const adapter: AxiosAdapter = async config => {
    const data = handler(config)
    const status = typeof data === 'number' ? data : 200
    const response = { status, statusText: '', data, config, headers: new AxiosHeaders() }
    if (status >= 400) throw new AxiosError('Request failed', undefined, config, undefined, response)
    return response
  }
  publicApi.defaults.adapter = api.defaults.adapter = adapter
}

afterEach(() => {
  cleanup()
  endSession()
  api.defaults.adapter = publicApi.defaults.adapter = original
  window.history.replaceState(null, '', '/')
  vi.useRealTimers()
})

test('signs in, checks account, sends bearer only to API and clears cache on sign out', async () => {
  const calls: string[] = []
  mockApi(config => {
    calls.push(config.url!)
    if (config.url === '/auth/login') {
      expect(config.headers.Authorization).toBeUndefined()
      expect(JSON.parse(config.data)).toEqual({ email: account.email, password })
      return credentials
    }
    expect(config.headers.Authorization).toBe('Bearer ' + credentials.accessToken)
    return account
  })
  start()
  fireEvent.change(screen.getByLabelText('Email address'), { target: { value: account.email } })
  fireEvent.change(screen.getByLabelText('Password'), { target: { value: password } })
  fireEvent.click(screen.getByRole('button', { name: 'Sign in' }))
  expect(await screen.findByRole('heading', { name: 'Student portal' })).toBeTruthy()
  fireEvent.click(screen.getByLabelText('Account menu'))
  fireEvent.click(screen.getByRole('link', { name: 'My account' }))
  expect(await screen.findByRole('heading', { name: 'Your account' })).toBeTruthy()
  fireEvent.click(screen.getByText('Refresh account'))
  await screen.findByText('Account refreshed.')
  expect(calls).toEqual(['/auth/login', '/users/me', '/users/me'])
  await expect(api.get('https://example.invalid/other')).rejects.toThrow('Invalid API destination')
  expect(localStorage.length + sessionStorage.length).toBe(0)
  queryClient.setQueryData(['private'], account)
  fireEvent.click(screen.getByText('Sign out'))
  expect(useSession.getState().session).toBeNull()
  expect(queryClient.getQueryData(['private'])).toBeUndefined()
})

test.each([401, 403, 500])('does not publish a partial session on profile failure %i', async status => {
  mockApi(c => c.url === '/auth/login' ? credentials : status)
  await expect(signIn(account.email, password)).rejects.toThrow()
  expect(useSession.getState().session).toBeNull()
})

test('expired sessions are cleared automatically', () => {
  vi.useFakeTimers()
  useSession.setState({ session: { ...session, expiresAt: Date.now() + 1000 } })
  start()
  act(() => vi.advanceTimersByTime(1000))
  expect(screen.getByText(/session expired/)).toBeTruthy()
  expect(useSession.getState().session).toBeNull()
})

test('pending profile and reserved role have distinct messages', () => {
  useSession.setState({ session: { ...session, account: { ...account, profileConfigured: false } } })
  start()
  expect(screen.getByText('Profile pending')).toBeTruthy()
  act(() => useSession.setState({ session: { ...session, account: { ...account, role: 'TPO_VOLUNTEER' } } }))
  expect(screen.getByText('Role unavailable')).toBeTruthy()
})

test('ordinary forbidden responses retain login, revoked credentials clear it', async () => {
  useSession.setState({ session })
  mockApi(c => c.url === '/users' ? 403 : 401)
  await expect(api.get('/users')).rejects.toThrow()
  expect(useSession.getState().session).toBe(session)
  await expect(api.get('/users/me')).rejects.toThrow()
  expect(useSession.getState().session).toBeNull()
})

test('wrong current password preserves a valid session, successful change ends it', async () => {
  useSession.setState({ session })
  mockApi(c => c.url === '/users/me' ? account : 401)
  await expect(changePassword(password, crypto.randomUUID())).rejects.toThrow()
  expect(useSession.getState().session?.account).toEqual(account)
  const next = crypto.randomUUID()
  mockApi(c => {
    expect(c.method).toBe('put')
    expect(JSON.parse(c.data)).toEqual({ currentPassword: password, newPassword: next })
    return 204
  })
  await changePassword(password, next)
  expect(useSession.getState().session).toBeNull()
})

test('password flows use separate public endpoints and field names', async () => {
  const calls: unknown[] = []
  mockApi(c => {
    expect(c.headers.Authorization).toBeUndefined()
    calls.push([c.url, JSON.parse(c.data)])
    return 204
  })
  const token = crypto.randomUUID()
  await requestReset(account.email)
  await setPassword('setup', token, password)
  await setPassword('reset', token, password)
  expect(calls).toEqual([
    ['/auth/forgot-password', { email: account.email }],
    ['/auth/setup-password', { token, password }],
    ['/auth/reset-password', { token, newPassword: password }],
  ])
})

test('recovery is generic and mismatched passwords stay in the browser', async () => {
  const handler = vi.fn(() => 202)
  mockApi(handler)
  start()
  fireEvent.click(screen.getByText('Forgot password?'))
  fireEvent.change(screen.getByLabelText('Email address'), { target: { value: account.email } })
  fireEvent.click(screen.getByText('Send reset code'))
  await screen.findByText(/If your account is eligible/)
  fireEvent.change(await screen.findByLabelText('New password'), { target: { value: password } })
  fireEvent.click(screen.getByRole('button', { name: 'Reset password' }))
  await waitFor(() => expect(screen.getByText('Passwords must match.')).toBeTruthy())
  expect(handler).toHaveBeenCalledTimes(1)
})

test.each(['setup', 'reset'])('removes the %s token from browser history', mode => {
  const token = crypto.randomUUID()
  window.history.replaceState(null, '', '/' + mode + '-password#token=' + token)
  expect(readEntry()).toEqual({ mode, token })
  expect(window.location.hash).toBe('')
})

test('password limits use code points and UTF-8 bytes', () => {
  expect(validatePassword('a'.repeat(11))).not.toBe(true)
  expect(validatePassword('😀'.repeat(18))).toBe(true)
  expect(validatePassword('😀'.repeat(19))).not.toBe(true)
})

test('rate limits display the retry delay', () => {
  expect(errorMessage({ isAxiosError: true, response: { status: 429, headers: { 'retry-after': '30' } } }, '')).toContain('30 seconds')
})
