import { z } from 'zod'
import { pageOf } from '@/components/shared/directory'
import { driveSchema } from '@/features/drives/data'

export const labels = { OFFERED: 'Pending', ACCEPTED: 'Accepted', DECLINED: 'Declined', EXPIRED: 'Expired' }
export const offerSchema = z.object({
  id: z.number(), applicationId: z.number(), driveId: z.number(), companyName: z.string(), jobRole: z.string(),
  fullName: z.string(), rollNo: z.string(), offerType: driveSchema.shape.driveType,
  ctcLpa: z.number().nullish(), monthlyStipend: z.number().nullish(),
  status: z.enum(['OFFERED', 'ACCEPTED', 'DECLINED', 'EXPIRED']),
  offeredAt: z.string(), responseDeadline: z.string(), respondedAt: z.string().nullish(), expiredAt: z.string().nullish(),
  joiningDate: z.string().nullish(), remarks: z.string().nullish(), declineReason: z.string().nullish(),
})
export type Offer = z.infer<typeof offerSchema>
export const offers = pageOf(offerSchema)
export const stats = z.object({
  totalOffers: z.number(), accepted: z.number(), declined: z.number(), pending: z.number(), expired: z.number(),
  uniqueStudentsWithOffers: z.number(), uniqueStudentsWithAcceptedOffers: z.number(),
  highestCtcLpa: z.number().nullish(), averageCtcLpa: z.number().nullish(),
})
export const time = (value: string) => new Date(value).toLocaleString()
export const zone = Intl.DateTimeFormat().resolvedOptions().timeZone
export function compensation(item: Pick<Offer, 'ctcLpa' | 'monthlyStipend'>) {
  return [item.ctcLpa && item.ctcLpa + ' LPA', item.monthlyStipend && '₹' + item.monthlyStipend.toLocaleString('en-IN') + '/month']
    .filter(Boolean).join(' · ') || 'No stipend specified'
}
