import { z } from 'zod'
import { pageOf } from '@/components/shared/directory'

const status = z.enum(['APPLIED', 'SHORTLISTED', 'SELECTED', 'REJECTED', 'WITHDRAWN'])
export const labels = {
  APPLIED: 'Applied', SHORTLISTED: 'Shortlisted', SELECTED: 'Selected', REJECTED: 'Rejected', WITHDRAWN: 'Withdrawn',
}
export const applicant = z.object({
  applicationId: z.number(), driveId: z.number(), studentId: z.number(),
  fullName: z.string(), rollNo: z.string(), email: z.string(), branchCode: z.string(),
  batchYear: z.number(), cgpa: z.number(), backlogs: z.number(), status,
  appliedAt: z.string(), withdrawnAt: z.string().nullish(),
})
export type Applicant = z.infer<typeof applicant>
export const applicants = pageOf(applicant)
export const statistics = z.object({
  driveId: z.number(), totalApplications: z.number(), nonWithdrawnApplications: z.number(),
  applied: z.number(), shortlisted: z.number(), selected: z.number(), rejected: z.number(), withdrawn: z.number(),
})
