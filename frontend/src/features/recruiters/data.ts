import { z } from 'zod'
import { api } from '@/api/client'
import { pageOf } from '@/components/shared/directory'

export const recruiterSchema = z.object({
  id: z.number().int().positive(), userId: z.number().int().positive(), email: z.string(),
  companyId: z.number().int().positive(), companyName: z.string(), designation: z.string().nullish(), createdAt: z.string(),
})
export type Recruiter = z.infer<typeof recruiterSchema>
export const recruiters = pageOf(recruiterSchema)

const identity = z.object({ id: z.number().int().positive(), email: z.string(), role: z.literal('COMPANY_RECRUITER') })
export const pendingAccount = identity.extend({ active: z.literal(true), profileConfigured: z.literal(false) })
export const pendingAccounts = pageOf(pendingAccount)
export type PendingAccount = z.infer<typeof pendingAccount>
const accountPage = pageOf(identity.extend({
  active: z.boolean(), passwordConfigured: z.boolean(), profileConfigured: z.boolean(),
}))

// GET /users/{id} omits passwordConfigured. Search the admin directory and verify the exact ID.
export async function getAccess(profile: Recruiter, signal: AbortSignal) {
  for (let page = 0; ; page++) {
    const response = await api.get('/users', {
      params: { role: 'COMPANY_RECRUITER', search: profile.email, page, size: 100 }, signal,
    })
    const result = accountPage.parse(response.data)
    const match = result.content.find(row => row.id === profile.userId && row.email === profile.email)
    if (match) return match
    if (!result.content.length || result.page !== page || (page + 1) * result.size >= result.totalElements) {
      throw new Error('Recruiter account could not be confirmed')
    }
  }
}
