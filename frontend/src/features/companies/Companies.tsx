import { useState } from 'react'
import { Link } from 'react-router'
import { useMutation } from '@tanstack/react-query'
import { ArrowUpRight, Building2, Plus, UsersRound } from 'lucide-react'
import { api } from '@/api/client'
import { Button } from '@/components/ui/button'
import { Card } from '@/components/ui/card'
import { Dialog } from '@/components/ui/dialog'
import { Field, Input } from '@/components/ui/field'
import { DirectoryTable, Failure, FilterBar, Heading, Results, useDirectory, useDirectoryQuery } from '@/components/shared/directory'
import { companies, companySchema, validWebsite, type Company } from './data'

function Website({ value }: { value: Company['website'] }) {
  if (!value || !validWebsite(value)) return <span className="text-muted-foreground">—</span>
  return <a className="inline-flex max-w-full items-center gap-1 text-sm text-primary hover:underline"
    href={value} target="_blank" rel="noopener noreferrer" title={value}>
    <span className="truncate">{new URL(value).host}</span><ArrowUpRight size={15} />
  </a>
}

function RecruiterLink({ company }: { company: Company }) {
  return <Link className="inline-flex items-center gap-1.5 rounded-md py-2 text-sm font-semibold text-primary hover:underline"
    aria-label={'Recruiters at ' + company.name} to={'/admin/recruiters?companyId=' + company.id}>
    <UsersRound size={16} />Recruiters
  </Link>
}

type Actions = { close: () => void; saved: (text: string) => void }

function CompanyEditor({ company, close, saved }: Actions & { company?: Company }) {
  const [edit, setEdit] = useState(!company)
  const [urlError, setUrlError] = useState('')
  const save = useMutation({
    mutationFn: async (body: { name: string; website: string | null }) => {
      const response = company ? await api.put('/companies/' + company.id, body) : await api.post('/companies', body)
      return companySchema.parse(response.data)
    },
    onSuccess: result => {
      close()
      saved(result.name + (company ? ' updated' : ' created'))
    },
    retry: false,
  })
  return <Dialog title={!company ? 'Add company' : edit ? 'Edit company' : 'Company details'}
    onDismiss={() => { if (!save.isPending) close() }}>
    {company && !edit ? <div className="grid gap-4">
      <h3 className="break-words text-lg font-semibold">{company.name}</h3>
      <div className="grid gap-1 text-sm text-muted-foreground">
        Website <Website value={company.website} />
      </div>
      <p className="text-sm text-muted-foreground">Company ID {company.id}<br />
        Created {new Date(company.createdAt).toLocaleString()}<br />
        Updated {new Date(company.updatedAt).toLocaleString()}</p>
      <div className="flex flex-wrap justify-between gap-2">
        <RecruiterLink company={company} /><Button onClick={() => setEdit(true)}>Edit company</Button>
      </div>
    </div> :
    <form className="grid gap-4" onSubmit={event => {
      event.preventDefault()
      const data = new FormData(event.currentTarget)
      const name = String(data.get('name')).trim()
      const website = String(data.get('website')).trim()
      if (website && !validWebsite(website)) {
        setUrlError('Use an HTTP or HTTPS address without sign-in credentials.')
        return
      }
      save.mutate({ name, website: website || null })
    }}>
      <Field label="Company name">{props =>
        <Input {...props} name="name" required pattern=".*\S.*" maxLength={180} defaultValue={company?.name} />}
      </Field>
      <Field label="Website (optional)" error={urlError}>{props =>
        <Input {...props} name="website" inputMode="url" maxLength={500} placeholder="https://example.org"
          defaultValue={company?.website ?? ''} onChange={() => setUrlError('')} />}
      </Field>
      <Failure error={save.error} />
      <div className="flex justify-end gap-2">
        <Button variant="outline" onClick={close} disabled={save.isPending}>Cancel</Button>
        <Button type="submit" busy={save.isPending}>Save company</Button>
      </div>
    </form>}
  </Dialog>
}

function CompanyDetails({ id, ...actions }: Actions & { id: number }) {
  const query = useDirectoryQuery('/companies/' + id, companySchema)
  if (query.isSuccess) return <CompanyEditor company={query.data} {...actions} />
  return <Dialog title="Company details" onDismiss={actions.close}>
    <Results query={query}>{() => null}</Results>
  </Dialog>
}

export default function Companies() {
  const directory = useDirectory('name')
  const query = useDirectoryQuery('/companies', companies, directory.params)
  const [selected, select] = useState<number | 'new'>()
  const actions = { close: () => select(undefined), saved: directory.saved }
  return <>
    <Heading title="Companies" description="Manage hiring partners and their recruiter relationships.">
      <Button onClick={() => select('new')}><Plus size={17} />Add company</Button>
    </Heading>
    <Card>
      <FilterBar placeholder="Search companies" maxSearch={180} sort={{ name: 'name', createdAt: 'created', updatedAt: 'updated', id: 'ID' }}
        apply={directory.setParams} refresh={query.refetch} fetching={query.isFetching} />
      <Results query={query}>{data =>
        <DirectoryTable caption="Companies" columns={['Company', 'Website', 'Last updated', 'Team', 'Actions']}
          result={data} page={directory.page} row={company =>
            <tr key={company.id} className="hover:bg-muted/50">
              <td><button className="flex max-w-64 items-center gap-3 text-left font-semibold hover:text-primary"
                onClick={() => select(company.id)}>
                <span className="rounded-lg bg-secondary p-2 text-primary"><Building2 size={18} /></span>
                <span className="whitespace-normal break-all">{company.name}</span>
              </button></td>
              <td className="max-w-48"><Website value={company.website} /></td>
              <td>{new Date(company.updatedAt).toLocaleDateString()}</td>
              <td><RecruiterLink company={company} /></td>
              <td className="text-right"><Button compact variant="outline" aria-label={'Manage ' + company.name}
                onClick={() => select(company.id)}>Manage</Button></td>
            </tr>} />}</Results>
    </Card>
    {selected === 'new' && <CompanyEditor {...actions} />}
    {typeof selected === 'number' && <CompanyDetails id={selected} {...actions} />}
    {directory.toast}
  </>
}
