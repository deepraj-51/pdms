import { QueryClient } from '@tanstack/react-query'
import { create } from 'zustand'
import { z } from 'zod'

export const accountSchema = z.object({
  id: z.number().int().positive(),
  email: z.string().min(1),
  role: z.enum(['TPO_ADMIN', 'STUDENT', 'COMPANY_RECRUITER', 'TPO_VOLUNTEER']),
  active: z.boolean(),
  profileConfigured: z.boolean(),
})

export type Account = z.infer<typeof accountSchema>
type Session = {
  account: Account
  token: string
  expiresAt: number
}

export const queryClient = new QueryClient()
export const useSession = create<{ session: Session | null; notice: string }>(() => ({
  session: null,
  notice: '',
}))

export function endSession(notice = '') {
  useSession.setState({ session: null, notice })
  queryClient.clear()
}

export function checkExpiry() {
  const { session } = useSession.getState()
  if (session && session.expiresAt <= Date.now()) {
    endSession('Your session expired. Sign in again.')
  }
}
