import { z } from 'zod'
import { pageOf } from '@/components/shared/directory'
import { branches, funnel, summary } from '@/features/dashboard/data'

const count = z.number().int().nonnegative()
const money = z.number().nonnegative().nullish()
const percent = z.number().min(0).max(100)
export const root = '/reports/placements/'
export const branchRows = z.array(branches.element.extend({ averageCtcLpa: money }))
export const trends = z.array(branchRows.element.omit({ branchName: true, branchCode: true }).extend({ batchYear: count }))
export const monthly = z.array(z.object({
  month: z.string(), applications: count, drivesPublished: count, offersIssued: count, accepted: count, declined: count,
}))
const performance = z.object({
  companyName: z.string(), applications: count, selected: count, offers: count, accepted: count,
  selectionRate: percent, acceptanceRate: percent,
})
export const companies = z.array(performance.extend({
  companyId: count, drives: count, uniqueStudentsRecruited: count, highestOfferedCtcLpa: money,
}))
export const drives = z.array(performance.extend({
  driveId: count, jobRole: z.string(), status: z.string(), participated: count, shortlisted: count,
}))
export const pipeline = funnel.extend({
  applicationToSelection: percent, selectionToOffer: percent, offerToAcceptance: percent, applicationToAcceptance: percent,
})
export const packages = z.object({
  summary: summary.shape.packages,
  distribution: z.array(z.object({ rangeLpa: z.string(), students: count })),
})
export const students = pageOf(z.object({
  studentId: count, rollNo: z.string(), fullName: z.string(), branchCode: z.string(), batchYear: count,
  cgpa: z.number(), applications: count, offers: count, companyName: z.string().nullish(), ctcLpa: money,
}))
