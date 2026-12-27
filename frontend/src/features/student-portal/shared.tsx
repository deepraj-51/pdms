import { useSearchParams } from 'react-router'
import { useMutation } from '@tanstack/react-query'
import { useState, type ReactNode } from 'react'
import axios from 'axios'
import { Failure, useDirectory } from '@/components/shared/directory'
import { Button } from '@/components/ui/button'
import { decision } from '@/features/drives/data'

export function useStudentList(sort: string) {
  const directory = useDirectory(sort)
  const [params, set] = useSearchParams()
  const raw = params.get('id')
  const id = raw && /^[1-9]\d*$/.test(raw) && Number.isSafeInteger(Number(raw)) ? Number(raw) : undefined
  const close = () => set({}, { replace: true })
  return {
    ...directory, id, close, show: (value: number) => set({ id: String(value) }),
    done: (message: string) => { directory.saved(message); close() },
  }
}

export function Panel({ title, children }: { title: string; children: ReactNode }) {
  return <section className="min-w-0 rounded-2xl border bg-card p-5">
    <h2 className="mb-3 font-semibold">{title}</h2>{children}
  </section>
}

export function Facts({ fields }: { fields: Record<string, ReactNode> }) {
  return <dl className="divide-y text-sm">
    {Object.entries(fields).map(([label, value]) => <div key={label} className="flex justify-between gap-4 py-2">
      <dt className="shrink-0 text-muted-foreground">{label}</dt><dd className="min-w-0 break-words text-right">{value}</dd>
    </div>)}
  </dl>
}

export type DetailProps = { id: number; close: () => void; done: (message: string) => void }
export function useAction(done: DetailProps['done']) {
  return useMutation({
    mutationFn: (perform: () => Promise<string>) => perform(),
    onSuccess: done, retry: false,
  })
}

export function ActionError({ error }: { error: unknown }) {
  const reasons = decision.shape.reasons.safeParse(axios.isAxiosError(error) && error.response?.data?.reasons)
  return <>
    <Failure error={error} />
    {reasons.success && <ul className="list-disc pl-5">{reasons.data.map(r => <li key={r.code}>{r.message}</li>)}</ul>}
  </>
}

export function ConfirmAction({ label, children, submit, busy }: {
  label: string; children: ReactNode; submit: () => void; busy: boolean
}) {
  const [review, setReview] = useState(false)
  return review ? <div className="grid gap-3 rounded-xl bg-muted p-4">
    {children}
    <div className="flex flex-wrap gap-2">
      <Button disabled={busy} variant="outline" onClick={() => setReview(false)}>Cancel</Button>
      <Button busy={busy} onClick={submit}>Confirm {label.toLowerCase()}</Button>
    </div>
  </div> : <Button onClick={() => setReview(true)}>{label}</Button>
}
