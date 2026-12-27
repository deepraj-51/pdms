import { useState } from 'react'
import { useMutation } from '@tanstack/react-query'
import { Link } from 'react-router'
import { z } from 'zod'
import { api } from '@/api/client'
import { useSession } from '@/stores/session'
import { Button } from '@/components/ui/button'
import { Dialog } from '@/components/ui/dialog'
import { Input, Select } from '@/components/ui/field'
import { DirectoryTable, Failure, FilterBar, Heading, pageOf, Results, useDirectory, useDirectoryQuery } from '@/components/shared/directory'

const roles = { STUDENT: 'Student', COMPANY_RECRUITER: 'Recruiter', TPO_ADMIN: 'Administrator', TPO_VOLUNTEER: 'Volunteer' }
const user = z.object({ id: z.number(), role: z.enum(rolesKeys()), email: z.string(),
  active: z.boolean(), profileConfigured: z.boolean(), createdAt: z.string().nullish() })
function rolesKeys() {
  return Object.keys(roles) as (keyof typeof roles)[]
}
const account = user.extend({ passwordConfigured: z.boolean(), createdAt: z.string() })
type RecordRow = z.infer<typeof account>
type Panel = 'new' | RecordRow

export default function Accounts() {
  const directory = useDirectory('email')
  const query = useDirectoryQuery('/users', pageOf(account), directory.params)
  const [panel, open] = useState<Panel>()
  const admin = useSession(s => s.session?.account.id)
  return <>
    <Heading title="Accounts" description="Review access, profile completion and password setup.">
      <Button onClick={() => open('new')}>Create account</Button>
    </Heading>
    <section className="rounded-xl border bg-card">
      <FilterBar placeholder="Search email" maxSearch={255} apply={directory.setParams} fetching={query.isFetching}
        refresh={query.refetch} sort={{ email: 'email', id: 'ID', role: 'role', active: 'access', createdAt: 'creation date' }}>
        <Select name="role" aria-label="Role"><option value="">All roles</option>
          {rolesKeys().map(key => <option key={key} value={key}>{roles[key]}</option>)}</Select>
        {[['active','Access','Active','Inactive'],['profileConfigured','Profile','Complete','Pending'],
          ['passwordConfigured','Password','Set','Unset']].map(([key,label,yes,no]) =>
          <Select key={key} name={key} aria-label={label}><option value="">{label} · All</option>
            <option value="true">{label} · {yes}</option><option value="false">{label} · {no}</option></Select>)}
      </FilterBar>
      <Results query={query}>{result => <DirectoryTable caption="Accounts" result={result} page={directory.page}
        columns={['Account','Role','Access','Profile','Password','Actions']} row={item =>
          <tr key={item.id}><td>{item.email}{admin === item.id && ' (you)'}<div className="text-xs text-muted-foreground">#{item.id}</div></td>
            <td>{roles[item.role]}</td><td className={item.active ? 'text-emerald-700' : 'text-muted-foreground'}>{item.active ? 'Active' : 'Inactive'}</td>
            <td>{item.profileConfigured ? 'Complete' : 'Pending'}</td><td>{item.passwordConfigured ? 'Set' : 'Unset'}</td>
            <td className="text-right"><Button compact variant="outline" onClick={() => open(item)}>Manage</Button></td></tr>} />}</Results>
    </section>
    {panel && <AccountDialog panel={panel} self={panel !== 'new' && panel.id === admin}
      close={() => open(undefined)} saved={directory.saved} />}
    {directory.toast}
  </>
}

function AccountDialog({ panel, self, close, saved }: {
  panel: Panel; self: boolean; close: () => void; saved: (message: string) => void
}) {
  const [role, setRole] = useState('')
  const [action, choose] = useState<'invite' | 'status'>()
  const create = useMutation({
    mutationFn: async (email: string) => user.parse((await api.post('/users', { email, role })).data),
    onSuccess: () => saved('Account created.'),
  })
  const item = panel === 'new' ? create.data : panel
  const change = useMutation({
    mutationFn: async (target: z.infer<typeof user>) => {
      if (action === 'invite') await api.post('/auth/invitations/' + target.id)
      else await api.put('/users/' + target.id + '/status', { active: !target.active })
    },
    onSuccess: () => {
      saved(action === 'invite' ? 'Invitation sent.' : 'Account access updated.')
      close()
    },
  })
  const busy = change.isPending || create.isPending
  const status = item?.active ? 'Deactivate' : 'Activate'
  return <Dialog title={item ? 'Account #' + item.id : 'New account'} onDismiss={() => { if (!busy) close() }}>
    {!item ? <form className="grid gap-4 text-sm" onSubmit={event => {
      event.preventDefault()
      create.mutate(String(new FormData(event.currentTarget).get('email')).trim())
    }}>
      <label>Email<Input name="email" type="email" maxLength={255} required disabled={busy} /></label>
      <label>Account role<Select required disabled={busy} value={role} onChange={event => setRole(event.target.value)}>
        <option value="">Choose a role</option>
        {rolesKeys().filter(key => key !== 'TPO_VOLUNTEER').map(key => <option key={key} value={key}>{roles[key]}</option>)}
      </Select></label>
      {role === 'TPO_ADMIN' && <label><input type="checkbox" required /> I confirm this person should have full administrator access.</label>}
      <p>Creation sends no email. Complete any required profile before sending an invitation.</p>
      <Failure error={create.error} /><Button type="submit" busy={busy}>Create</Button>
    </form> : <div className="grid gap-4 break-words text-sm">
      <div><strong>{item.email}</strong><p>{roles[item.role]} · {item.active ? 'Active' : 'Inactive'}</p>
        {item.createdAt && <p className="text-muted-foreground">Created {new Date(item.createdAt).toLocaleString()}</p>}</div>
      {action ? <>
        <p>{action === 'invite' ? 'Email a password setup code? Any previous invitation will stop working.'
          : item.active ? 'Deactivate this account? Current sessions, invitations and reset codes will stop working.'
          : 'Restore access? Previously revoked sessions and codes will stay invalid.'}</p>
        <Failure error={change.error} />
        <div className="flex flex-wrap justify-end gap-2">
          <Button variant="outline" disabled={busy} onClick={() => { choose(undefined); change.reset() }}>Cancel</Button>
          <Button variant={action === 'status' && item.active ? 'destructive' : 'primary'} busy={busy}
            onClick={() => change.mutate(item)}>Confirm {action === 'invite' ? 'invitation' : status.toLowerCase()}</Button>
        </div>
      </> : <>
        {!item.profileConfigured && (item.role === 'STUDENT' || item.role === 'COMPANY_RECRUITER') &&
          <Link className="text-primary underline" to={item.role === 'STUDENT' ? '/admin/students' : '/admin/recruiters'}>
            Link this account to a {roles[item.role].toLowerCase()} profile</Link>}
        <Link className="text-primary underline" to={'/admin/audit-logs?actorId=' + item.id}>View actions by this account</Link>
        {self ? <p>You cannot deactivate your own account.</p> :
          <div className="flex flex-wrap gap-2">
            {item.active && item.profileConfigured && item.role !== 'TPO_VOLUNTEER' && (panel === 'new' || !panel.passwordConfigured) &&
              <Button onClick={() => choose('invite')}>Send invitation</Button>}
            <Button variant="outline" onClick={() => choose('status')}>{status}</Button>
          </div>}
      </>}
    </div>}
  </Dialog>
}
