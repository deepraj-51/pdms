import { z } from 'zod'
import { pageOf } from '@/components/shared/directory'
import { decision, driveSchema } from '@/features/drives/data'
import { applicant } from '@/features/applications/data'
import { outcomes, roundSchema } from '@/features/rounds/data'

export const me = '/students/me'
export const profile = z.object({
  id: z.number(), fullName: z.string(), rollNo: z.string(), branchName: z.string(), branchCode: z.string(),
  batchYear: z.number(), cgpa: z.number(), backlogs: z.number(), verified: z.boolean(), verifiedAt: z.string().nullish(),
})
const role = z.object({ driveId: z.number(), companyName: z.string(), jobRole: z.string(), ctcLpa: z.number().nullish() })
export const opportunity = role.extend({
  ...decision.shape, driveType: driveSchema.shape.driveType, deadline: z.string(),
})
export const drives = pageOf(opportunity)
export const application = role.extend({
  id: z.number(), status: applicant.shape.status, appliedAt: z.string(), withdrawnAt: z.string().nullish(),
})
export type Application = z.infer<typeof application>
export const applications = pageOf(application)
export const history = z.array(z.object({ round: roundSchema, result: outcomes.nullish() }))
const packages = z.object({
  highestOfferedCtcLpa: z.number().nullish(), highestAcceptedCtcLpa: z.number().nullish(),
  placementPolicyThresholdLpa: z.number().nullish(),
})
export const summary = packages.extend({
  totalOffers: z.number(), acceptedOffers: z.number(), declinedOffers: z.number(), pendingOffers: z.number(),
  expiredOffers: z.number(), hasAcceptedFullTimeOffer: z.boolean(),
})
export const dashboard = z.object({
  profile: profile.pick({ verified: true, branchCode: true, batchYear: true }),
  opportunities: z.object({ openDrives: z.number(), eligibleDrives: z.number() }),
  applications: z.object({ total: z.number(), applied: z.number(), shortlisted: z.number(), selected: z.number(),
    rejected: z.number(), withdrawn: z.number() }),
  offers: z.object({ total: z.number(), pending: z.number(), accepted: z.number() }),
  placement: packages.extend({ placed: z.boolean() }),
  upcomingDeadlines: z.array(opportunity),
  participatingRounds: z.array(z.object({ roundId: z.number(), name: z.string(), jobRole: z.string(), scheduledAt: z.string() })),
  pendingOffers: z.array(z.object({ offerId: z.number(), companyName: z.string(), responseDeadline: z.string() })),
  recentApplications: z.array(z.object({ applicationId: z.number(), jobRole: z.string(), status: applicant.shape.status, updatedAt: z.string() })),
})
export const lpa = (value?: number | null) => value == null ? '—' : value + ' LPA'
