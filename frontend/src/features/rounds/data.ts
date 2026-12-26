import { z } from 'zod'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { api } from '@/api/client'

const status = z.enum(['SCHEDULED', 'IN_PROGRESS', 'COMPLETED'])
export const roundSchema = z.object({
  id: z.number(), driveId: z.number(), name: z.string(), seqNo: z.number(), status,
  scheduledAt: z.string().nullish(), venue: z.string().nullish(), instructions: z.string().nullish(),
  startedAt: z.string().nullish(), completedAt: z.string().nullish(),
})
export const plan = z.array(roundSchema)
export type Round = z.infer<typeof roundSchema>
export const outcomes = z.enum(['PASSED', 'FAILED', 'ABSENT'])
export const summary = z.object({
  status, totalCandidates: z.number(), pending: z.number(), passed: z.number(), failed: z.number(),
  absent: z.number(), readyForPublication: z.boolean(),
})
export const candidates = z.array(z.object({ applicationId: z.number(), rollNo: z.string(), fullName: z.string() }))
export const results = z.array(z.object({ applicationId: z.number(), result: outcomes.nullish() }))
export const imported = z.object({ processed: z.number(), changed: z.number() })
export const rowErrors = z.array(z.object({ row: z.number(), field: z.string(), message: z.string() }))

export function useRoundMutation<T>(perform: (input: T) => Promise<string>, done: (message: string) => void) {
  const client = useQueryClient()
  return useMutation({
    mutationFn: perform, retry: false,
    onSuccess: async message => {
      await Promise.all(['directory', 'admin-dashboard'].map(key => client.invalidateQueries({ queryKey: [key] })))
      done(message)
    },
  })
}

export async function download(id: number, kind: 'template' | 'export', signal: AbortSignal) {
  const response = await api.get<Blob>(`/rounds/${id}/results/${kind}`, { responseType: 'blob', signal })
  if (signal.aborted) return
  if (response.data.type.split(';')[0] !== 'text/csv') throw new Error('Unexpected file type')
  const link = document.createElement('a')
  link.download = `round-${id}-${kind === 'template' ? 'template' : 'results'}.csv`
  link.href = URL.createObjectURL(response.data)
  try {
    link.click()
  } finally {
    window.setTimeout(() => URL.revokeObjectURL(link.href), 1000)
  }
}
