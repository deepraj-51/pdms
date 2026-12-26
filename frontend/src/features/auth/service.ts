import axios from 'axios'
import { z } from 'zod'
import { api, publicApi } from '@/api/client'
import { accountSchema, endSession, useSession } from '@/stores/session'

const loginSchema = z.object({
  accessToken: z.string().min(1),
  tokenType: z.literal('Bearer'),
  expiresIn: z.number().int().positive(),
})

export async function signIn(email: string, password: string) {
  const response = await publicApi.post('/auth/login', { email: email.trim(), password })
  const login = loginSchema.parse(response.data)
  const expiresAt = Date.now() + login.expiresIn * 1000
  const profile = await publicApi.get('/users/me', {
    headers: { Authorization: 'Bearer ' + login.accessToken },
  })
  const account = accountSchema.parse(profile.data)
  if (!account.active || expiresAt <= Date.now()) throw new Error('Unavailable account')
  useSession.setState({ session: { account, token: login.accessToken, expiresAt }, notice: '' })
}

export async function refreshAccount() {
  const { session } = useSession.getState()
  if (!session) return
  const account = accountSchema.parse((await api.get('/users/me')).data)
  if (useSession.getState().session !== session) return
  if (!account.active || account.id !== session.account.id) {
    endSession('Account access changed. Sign in again.')
    return
  }
  useSession.setState({ session: { ...session, account } })
}

export async function changePassword(currentPassword: string, newPassword: string) {
  const { session } = useSession.getState()
  try {
    await api.put('/auth/change-password', { currentPassword, newPassword })
  } catch (error) {
    // Spring also returns 401 for an incorrect current password. Check the session separately.
    if (axios.isAxiosError(error) && error.response?.status === 401 && useSession.getState().session === session) {
      await refreshAccount()
    }
    throw error
  }
  if (useSession.getState().session === session) endSession('Password changed. Sign in with your new password.')
}

export async function setPassword(kind: 'setup' | 'reset', token: string, password: string) {
  const payload = kind === 'setup' ? { token, password } : { token, newPassword: password }
  await publicApi.post('/auth/' + kind + '-password', payload)
}

export async function requestReset(email: string) {
  await publicApi.post('/auth/forgot-password', { email: email.trim() })
}
