import { z } from 'zod'
import { pageOf } from '@/components/shared/directory'

export const studentSchema = z.object({
  id: z.number(), userId: z.number(), email: z.string(), active: z.boolean(), passwordConfigured: z.boolean(),
  rollNo: z.string(), fullName: z.string(), branchCode: z.string(), branchName: z.string(),
  batchYear: z.number(), cgpa: z.number(), backlogs: z.number(), verified: z.boolean(), verifiedAt: z.string().nullish(),
})
export type Student = z.infer<typeof studentSchema>
export const studentPage = pageOf(studentSchema)
export const account = z.object({ id: z.number().positive(), email: z.string(), role: z.literal('STUDENT'),
  active: z.literal(true), profileConfigured: z.literal(false) })
export const accounts = pageOf(account)
export type Account = z.infer<typeof account>
export const importResult = z.object({
  successfulRows: z.number(), failedRows: z.number(), totalRows: z.number(),
  errors: z.array(z.object({ rowNumber: z.number(), field: z.string(), message: z.string() })),
})
export const csvHeaders = 'email,rollNo,fullName,branchCode,batchYear,cgpa,backlogs'
