import { useState } from 'react'
import { useSearchParams } from 'react-router'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Building2, Mail, Pencil, Plus, X } from 'lucide-react'
import { api } from '@/api/client'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card } from '@/components/ui/card'
import { Dialog } from '@/components/ui/dialog'
import { DirectoryTable, Failure, FilterBar, Heading, Results, useDirectory, useDirectoryQuery } from '@/components/shared/directory'
import { companySchema, type CompanyChoice } from '@/features/companies/data'
import { getAccess, recruiterSchema, recruiters, type Recruiter } from './data'
import { RecruiterForm } from './RecruiterForm'
import { CompanyPicker } from './Pickers'

type Actions = { close: () => void; saved: (text: string) => void }

function Profile({ record, edit, close, saved }: Actions & { record: Recruiter; edit: () => void }) {
  const [confirm, setConfirm] = useState(false)
  const access = useQuery({
    queryKey: ['directory', 'recruiter-access', record.userId, record.email],
    queryFn: ({ signal }) => getAccess(record, signal), retry: false,
  })
  const invitation = useMutation({
    retry: false,
    mutationFn: async () => { await api.post('/auth/invitations/' + record.userId) },
    onSuccess: () => { close(); saved('Invitation sent to ' + record.email) },
  })
  return <Dialog title={confirm ? 'Send invitation' : 'Recruiter profile'} onDismiss={() => { if (!invitation.isPending) close() }}>
    <div className="grid gap-4">
      <div className="break-words">
        <h3 className="font-semibold">{record.companyName}</h3>
        <p className="break-all text-sm">{record.email}</p>
      </div>
      <dl className="grid grid-cols-2 gap-3 rounded-xl bg-muted p-4 text-sm">
        {Object.entries({ Designation: record.designation || '—', Created: new Date(record.createdAt).toLocaleDateString(),
          'Profile ID': record.id, 'Account ID': record.userId }).map(([label, value]) =>
          <div key={label}><dt className="text-xs text-muted-foreground">{label}</dt>
            <dd className="break-words font-semibold">{value}</dd></div>)}
      </dl>
      <Results query={access}>{account => {
        const eligible = account.active && account.profileConfigured && !account.passwordConfigured
        return <>
          <div className="flex flex-wrap gap-2">
            <Badge tone={account.active ? 'success' : 'neutral'}>{account.active ? 'Active' : 'Inactive'}</Badge>
            <Badge tone={account.passwordConfigured ? 'info' : 'warning'}>{account.passwordConfigured ? 'Password configured' : 'Password not set'}</Badge>
          </div>
          {eligible && (confirm ? <>
            <p className="text-sm">Send a setup email to the address above? This replaces any unused invitation.</p>
            <Failure error={invitation.error} />
            <div className="flex justify-end gap-2">
              <Button variant="outline" disabled={invitation.isPending} onClick={() => { invitation.reset(); setConfirm(false) }}>Cancel</Button>
              <Button busy={invitation.isPending} onClick={() => invitation.mutate()}>Send email</Button>
            </div>
          </> : <Button onClick={() => setConfirm(true)}><Mail size={16} />Send invitation</Button>)}
        </>
      }}</Results>
      {!confirm && <Button variant="outline" onClick={edit}><Pencil size={16} />Edit recruiter</Button>}
    </div>
  </Dialog>
}

function Details({ id, done, ...actions }: Actions & { id: number; done: (record: Recruiter) => void }) {
  const query = useDirectoryQuery('/recruiters/' + id, recruiterSchema)
  const [edit, setEdit] = useState<Recruiter>()
  if (edit) return <RecruiterForm profile={edit} close={() => setEdit(undefined)}
    done={value => { done(value); setEdit(undefined) }} />
  if (!query.isSuccess) return <Dialog title="Recruiter profile" onDismiss={actions.close}>
    <Results query={query}>{() => null}</Results>
  </Dialog>
  return <Profile record={query.data} edit={() => setEdit(query.data)} {...actions} />
}

function Directory({ company }: { company?: CompanyChoice }) {
  const [, setSearch] = useSearchParams()
  const directory = useDirectory('email')
  const client = useQueryClient()
  const query = useDirectoryQuery('/recruiters', recruiters, {
    ...directory.params, ...(company ? { companyId: company.id } : {}),
  })
  const [selected, select] = useState<number | 'new' | 'filter'>()
  const close = () => select(undefined)
  const done = (record: Recruiter) => {
    client.setQueryData(['directory', '/recruiters/' + record.id, {}], record)
    directory.saved(selected === 'new' ? 'Recruiter created' : 'Recruiter updated')
    select(record.id)
  }
  return <>
    <Heading title="Recruiters" description="Manage company contacts, profiles and password invitations.">
      <Button onClick={() => select('new')}><Plus size={17} />Add recruiter</Button>
    </Heading>
    <Card>
      <FilterBar placeholder="Search email, company or designation" maxSearch={255}
        sort={{ email: 'email', companyName: 'company', designation: 'designation', createdAt: 'created', id: 'ID' }}
        apply={directory.setParams} refresh={query.refetch} fetching={query.isFetching}
        onClear={() => { if (company) setSearch({}) }}>
        <Button variant={company ? 'secondary' : 'outline'} onClick={() => select('filter')}>
          <Building2 size={16} /><span className="max-w-40 truncate">{company?.name ?? 'All companies'}</span>
        </Button>
        {company && <Button compact variant="ghost" aria-label="Clear company filter" onClick={() => setSearch({})}><X size={17} /></Button>}
      </FilterBar>
      <Results query={query}>{data =>
        <DirectoryTable caption="Recruiters" columns={['Recruiter email', 'Company', 'Designation', 'Created', 'Actions']}
          result={data} page={directory.page} row={record =>
            <tr key={record.id} className="hover:bg-muted/50">
              <td className="max-w-64"><button className="block max-w-full truncate font-semibold hover:text-primary hover:underline"
                title={record.email} onClick={() => select(record.id)}>{record.email}</button></td>
              <td className="max-w-56 truncate" title={record.companyName}>{record.companyName}</td>
              <td className="max-w-48 truncate" title={record.designation ?? undefined}>{record.designation || '—'}</td>
              <td>{new Date(record.createdAt).toLocaleDateString()}</td>
              <td className="text-right"><Button compact variant="secondary" aria-label={'View ' + record.email}
                onClick={() => select(record.id)}>View</Button></td>
            </tr>} />}</Results>
    </Card>
    {selected === 'filter' && <Dialog title="Filter by company" onDismiss={close}>
      <CompanyPicker choose={choice => { close(); setSearch({ companyId: String(choice.id) }) }} />
    </Dialog>}
    {selected === 'new' && <RecruiterForm initialCompany={company} close={close} done={done} />}
    {typeof selected === 'number' && <Details id={selected} close={close} done={done} saved={directory.saved} />}
    {directory.toast}
  </>
}

function ScopedDirectory({ id }: { id: number }) {
  const query = useDirectoryQuery('/companies/' + id, companySchema)
  const [, setSearch] = useSearchParams()
  return <>
    {query.isError && <Button variant="outline" onClick={() => setSearch({})}>All recruiters</Button>}
    <Results query={query}>{company => <Directory company={company} />}</Results>
  </>
}

export default function Recruiters() {
  const [search] = useSearchParams()
  const id = Number(search.get('companyId'))
  return Number.isSafeInteger(id) && id > 0 ? <ScopedDirectory key={id} id={id} /> : <Directory />
}
