import { z } from 'zod'
import { pageOf } from '@/components/shared/directory'

export const option = z.object({ code: z.string(), name: z.string() })
export const branchSchema = option.extend({
  id: z.number(), active: z.boolean(), createdAt: z.string(), updatedAt: z.string(),
})
export const branchPage = pageOf(branchSchema)
export const options = z.array(option)
export type Branch = z.infer<typeof branchSchema>
