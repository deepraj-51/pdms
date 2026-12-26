import { useState } from 'react'
import { useMutation } from '@tanstack/react-query'
import { api } from '@/api/client'
import { Failure } from '@/components/shared/directory'
import { Button } from '@/components/ui/button'
import { Dialog } from '@/components/ui/dialog'
import { Field, Input } from '@/components/ui/field'
import type { CompanyChoice } from '@/features/companies/data'
import { CompanyPicker, RecruiterAccountPicker } from './Pickers'
import { pendingAccount, recruiterSchema, type PendingAccount, type Recruiter } from './data'

export function RecruiterForm({ initialCompany, profile, close, done }: {
  initialCompany?: CompanyChoice; profile?: Recruiter; close: () => void; done: (profile: Recruiter) => void
}) {
  const [company, setCompany] = useState<CompanyChoice | undefined>(
    profile ? { id: profile.companyId, name: profile.companyName } : initialCompany)
  const [pickCompany, setPickCompany] = useState(!company)
  const [existing, setExisting] = useState(false)
  const [target, setTarget] = useState<PendingAccount>()
  const [designation, setDesignation] = useState(profile?.designation ?? '')
  const [email, setEmail] = useState('')
  const save = useMutation({
    retry: false,
    mutationFn: async (selected: CompanyChoice) => {
      const body = { companyId: selected.id, designation: designation.trim() || null }
      if (profile) {
        const response = await api.put('/recruiters/' + profile.id, body)
        return recruiterSchema.parse(response.data)
      }
      let identity = target
      if (!identity) {
        const created = await api.post('/users', { email: email.trim(), role: 'COMPANY_RECRUITER' })
        identity = pendingAccount.parse(created.data)
        setTarget(identity)
      }
      const response = await api.post('/recruiters', { ...body, userId: identity.id })
      return recruiterSchema.parse(response.data)
    },
    onSuccess: result => done(result),
  })
  const dismiss = () => { if (!save.isPending) close() }
  return <Dialog title={pickCompany ? 'Choose company' : profile ? 'Edit recruiter' : 'Add recruiter'} onDismiss={dismiss}>
    {pickCompany || !company ? <>
      <CompanyPicker choose={item => { setCompany(item); setPickCompany(false) }} />
      <Button className="mt-3" variant="ghost" onClick={() => company ? setPickCompany(false) : close()}>Cancel</Button>
    </> : <div className="grid gap-4">
      <div className="flex items-center justify-between gap-2 rounded-lg bg-muted p-3 text-sm">
        <div className="min-w-0 break-words"><p className="text-xs text-muted-foreground">Company</p><strong>{company.name}</strong></div>
        <Button compact variant="outline" disabled={save.isPending} onClick={() => setPickCompany(true)}>Change company</Button>
      </div>
      {!profile && !target && <div className="flex gap-2">
        {[false, true].map(value => <Button key={String(value)} compact disabled={save.isPending} aria-pressed={existing === value}
          variant={existing === value ? 'secondary' : 'outline'} onClick={() => { setExisting(value); save.reset() }}>
          {value ? 'Existing account' : 'New account'}
        </Button>)}
      </div>}
      {existing && !target ? <RecruiterAccountPicker choose={setTarget} /> :
        <form className="grid gap-4" onSubmit={event => { event.preventDefault(); save.mutate(company) }}>
          {profile || target ? <div className="break-all text-sm">
            <p className="mb-1 text-muted-foreground">Recruiter account</p>
            {profile?.email ?? target?.email}
            {existing && <Button compact variant="ghost" disabled={save.isPending}
              onClick={() => { setTarget(undefined); save.reset() }}>Change account</Button>}
          </div> : <Field label="Recruiter email">{props =>
            <Input {...props} name="email" required type="email" maxLength={255} disabled={save.isPending}
              value={email} onChange={event => setEmail(event.target.value)} />}
          </Field>}
          <Field label="Designation (optional)">{props =>
            <Input {...props} name="designation" maxLength={120} placeholder="Campus recruiter" disabled={save.isPending}
              value={designation} onChange={event => setDesignation(event.target.value)} />}
          </Field>
          <p className="text-sm text-muted-foreground">{profile
            ? 'A recruiter assigned to a drive cannot move to another company. Their designation can still be updated.'
            : 'Confirm the company and email before linking. Send an invitation separately after creation.'}</p>
          {save.isError && target && !existing && <p className="text-sm">Account created. Retry with this account or use Existing account to resume later.</p>}
          <Failure error={save.error} />
          <div className="flex justify-end gap-2">
            <Button variant="outline" disabled={save.isPending} onClick={dismiss}>Cancel</Button>
            <Button type="submit" busy={save.isPending}>{profile ? 'Save changes' : 'Create recruiter'}</Button>
          </div>
        </form>}
    </div>}
  </Dialog>
}
