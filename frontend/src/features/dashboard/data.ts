import { useQuery } from '@tanstack/react-query'
import { z } from 'zod'
import { api } from '@/api/client'

const count = z.number().int().nonnegative()
const percent = z.number().min(0).max(100)
const money = z.number().nonnegative().nullish()
export const summary = z.object({
  students: z.object({
    total: count, verified: count, unverified: count, placed: count, unplaced: count,
    placementPercentage: percent,
  }),
  recruitment: z.object({
    participatingCompanies: count, totalDrives: count, activeDrives: count, completedDrives: count,
  }),
  offers: z.object({ total: count, accepted: count, declined: count, pending: count, expired: count }),
  packages: z.object({
    highestCtcLpa: money, averageCtcLpa: money, medianCtcLpa: money, lowestCtcLpa: money,
    acceptedStipends: count, averageMonthlyStipend: money, highestMonthlyStipend: money,
  }),
  upcomingDeadlines: z.array(z.object({
    driveId: count, companyName: z.string(), jobRole: z.string(), deadline: z.iso.datetime({ offset: true }),
  })),
})
export const funnel = z.object({
  applications: count, participated: count, shortlisted: count, selected: count,
  offers: count, accepted: count,
})
export const branches = z.array(z.object({
  branchCode: z.string(), branchName: z.string(), students: count, placed: count,
  unplaced: count, placementPercentage: percent,
}))
const trends = z.array(z.object({ batchYear: z.number().int() }))

export type Summary = z.infer<typeof summary>
export type Funnel = z.infer<typeof funnel>
export type Branch = z.infer<typeof branches>[number]
export type Scope = { batchYear?: number; branchCode?: string }

function useReport<T>(path: string, schema: z.ZodType<T>, scope: Scope) {
  return useQuery({
    queryKey: ['admin-dashboard', path, scope],
    queryFn: async ({ signal }) => {
      const response = await api.get(path, { params: scope, signal })
      return schema.parse(response.data)
    },
    staleTime: 60_000,
    retry: false,
  })
}

export function useDashboard(scope: Scope) {
  const overview = useReport('/dashboard/admin', summary, scope)
  const progression = useReport('/reports/placements/funnel', funnel, scope)
  // Keep both pickers independent so an empty combination can always be changed.
  const years = useReport('/reports/placements/trends', trends, {})
  const options = useReport('/reports/placements/branches', branches, {})
  const breakdown = useReport('/reports/placements/branches', branches, scope)
  const queries: { isFetching: boolean; refetch: () => Promise<unknown> }[] =
    [overview, progression, years, options]
  if (scope.batchYear || scope.branchCode) queries.push(breakdown)

  return {
    overview, progression, years, options, breakdown,
    refreshing: queries.some(query => query.isFetching),
    refresh: () => queries.forEach(query => { void query.refetch() }),
  }
}

export const number = (value: number) => value.toLocaleString('en-IN', { maximumFractionDigits: 2 })
export const amount = (value: number | null | undefined, suffix = '') =>
  value == null ? '—' : '₹' + number(value) + suffix
