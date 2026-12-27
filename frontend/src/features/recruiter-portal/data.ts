import { z } from 'zod'
import { pageOf, useDirectoryQuery } from '@/components/shared/directory'
import { applicant } from '@/features/applications/data'
import { driveSchema } from '@/features/drives/data'
import { offerSchema } from '@/features/offers/data'

const assigned = z.object({
  driveId: z.number(), jobRole: z.string(), status: driveSchema.shape.status,
  applicants: z.number(), selected: z.number(), offers: z.number(), accepted: z.number(),
})
export type Assigned = z.infer<typeof assigned>
const dashboard = z.object({
  companyName: z.string(), assignedDrives: z.number(), activeDrives: z.number(),
  totalApplicants: z.number(), shortlisted: z.number(), selected: z.number(),
  offersIssued: z.number(), offersAccepted: z.number(), acceptanceRate: z.number(),
  pendingRoundResults: z.number(), drives: z.array(assigned),
  activeRounds: z.array(z.object({
    roundId: z.number(), driveId: z.number(), name: z.string(), jobRole: z.string(), scheduledAt: z.string().nullish(),
  })),
})
export function useAssignments() {
  return useDirectoryQuery('/dashboard/recruiter', dashboard)
}

// Keep the recruiter projections limited to the fields returned to assigned staff.
export const applicants = pageOf(applicant.pick({
  applicationId: true, rollNo: true, fullName: true, branchCode: true, batchYear: true, status: true,
}))
export const offers = pageOf(offerSchema.pick({
  id: true, applicationId: true, rollNo: true, fullName: true, offerType: true,
  ctcLpa: true, monthlyStipend: true, status: true, responseDeadline: true,
}))
