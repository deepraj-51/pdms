import { z } from 'zod'
import { pageOf } from '@/components/shared/directory'

export const types = { FULL_TIME: 'Full time', INTERNSHIP: 'Internship', INTERN_PLUS_FTE: 'Internship + full time' }
export const statuses = { DRAFT: 'Draft', OPEN: 'Open', CLOSED: 'Closed', COMPLETED: 'Completed', CANCELLED: 'Cancelled' }
export type Status = keyof typeof statuses
export const transitions: Record<Status, Status[]> = {
  DRAFT: ['OPEN', 'CANCELLED'], OPEN: ['CLOSED', 'CANCELLED'], CLOSED: ['COMPLETED', 'CANCELLED'],
  COMPLETED: [], CANCELLED: [],
}
export const driveSchema = z.object({
  id: z.number(), companyId: z.number(), companyName: z.string(), jobRole: z.string(),
  driveType: z.enum(['FULL_TIME', 'INTERNSHIP', 'INTERN_PLUS_FTE']), ctcLpa: z.number().nullish(),
  batchYear: z.number(), minCgpa: z.number(), maxBacklogs: z.number(), apply2nMinus1Rule: z.boolean(),
  deadline: z.string(), status: z.enum(['DRAFT','OPEN','CLOSED','COMPLETED','CANCELLED']),
  acceptingApplications: z.boolean(), branchCodes: z.array(z.string()), recruiterIds: z.array(z.number()),
})
export type Drive = z.infer<typeof driveSchema>
export const drives = pageOf(driveSchema)
export const decision = z.object({
  eligible: z.boolean(), reasons: z.array(z.object({ code: z.string(), message: z.string() })),
})

export function localTime(instant: string) {
  const date = new Date(instant)
  return new Date(date.getTime() - date.getTimezoneOffset() * 60000).toISOString().slice(0, 19)
}
export type Save = (suffix: string, body: object, message: string) => void
