import { z } from 'zod'
import { pageOf } from '@/components/shared/directory'

export const companySchema = z.object({
  id: z.number().int().positive(), name: z.string(), website: z.string().nullish(),
  createdAt: z.string(), updatedAt: z.string(),
})
export const companies = pageOf(companySchema)
export type Company = z.infer<typeof companySchema>
export type CompanyChoice = Pick<Company, 'id' | 'name'>

export function validWebsite(value: string) {
  if (!/^https?:\/\//i.test(value) || /[\s\\]/.test(value)) return false
  try {
    const url = new URL(value)
    return !!url.hostname && !url.username && !url.password
  } catch {
    return false
  }
}
