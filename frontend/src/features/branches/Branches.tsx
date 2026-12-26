import { useState } from 'react'
import { useMutation } from '@tanstack/react-query'
import { Plus } from 'lucide-react'
import { api } from '@/api/client'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card } from '@/components/ui/card'
import { Dialog } from '@/components/ui/dialog'
import { Field, Input, Select } from '@/components/ui/field'
import { DirectoryTable, Failure, FilterBar, Heading, Results, useDirectory, useDirectoryQuery } from '@/components/shared/directory'
import { branchPage, branchSchema, type Branch } from './data'

type Mode = 'create' | 'rename' | 'status' | 'details'
type Props = { close: () => void; saved: (message: string) => void }

function BranchDialog({ branch, close, saved }: Props & { branch?: Branch }) {
  const [mode, setMode] = useState<Mode>(branch ? 'details' : 'create')
  const status = branch?.active ? 'Deactivate' : 'Activate'
  const titles = { create: 'Add branch', rename: 'Rename branch', status: status + ' branch', details: 'Branch details' }
  const mutation = useMutation({
    mutationFn: async (form: FormData) => {
      const name = String(form.get('name') ?? '').trim()
      const code = String(form.get('code') ?? '').trim().toUpperCase()
      if (!branch) return api.post('/branches', { code, name })
      if (mode === 'rename') return api.put('/branches/' + branch.id, { name })
      return api.put('/branches/' + branch.id + '/status', { active: !branch.active })
    },
    onSuccess: () => {
      close()
      saved(!branch ? 'Branch created' : mode === 'rename' ? 'Branch renamed' : status + 'd ' + branch.code)
    },
  })
  const dismiss = () => { if (!mutation.isPending) close() }
  return <Dialog title={titles[mode]} onDismiss={dismiss}>
    {mode === 'details' && branch ? <div className="grid gap-4">
      <div className="break-words"><strong>{branch.code} · {branch.name}</strong></div>
      <div><Badge tone={branch.active ? 'success' : 'neutral'}>{branch.active ? 'Active' : 'Inactive'}</Badge></div>
      <p className="text-sm text-muted-foreground">Created {new Date(branch.createdAt).toLocaleString()}<br />
        Updated {new Date(branch.updatedAt).toLocaleString()}</p>
      <div className="flex flex-wrap gap-2">
        <Button onClick={() => setMode('rename')}>Rename</Button>
        <Button variant="outline" onClick={() => setMode('status')}>{status}</Button>
      </div>
    </div> :
    <form className="grid gap-4" onSubmit={event => {
      event.preventDefault()
      mutation.mutate(new FormData(event.currentTarget))
    }}>
      {mode === 'status' ? <p className="text-sm">{status} {branch?.name} ({branch?.code})?
        {branch?.active && ' Existing records will remain linked. New students cannot be assigned to this branch.'}</p> :
        <>
          <Field label="Branch code">{props => <Input {...props} name="code" required pattern=".*\S.*" maxLength={20}
            placeholder="CSE" readOnly={!!branch} defaultValue={branch?.code} />}</Field>
          <Field label="Branch name">{props => <Input {...props} name="name" required pattern=".*\S.*" maxLength={120}
            defaultValue={branch?.name} placeholder="Computer Science" />}</Field>
          <p className="text-sm text-muted-foreground">The code is permanent after creation.</p>
        </>}
      <Failure error={mutation.error} />
      <div className="flex justify-end gap-2">
        <Button variant="outline" disabled={mutation.isPending} onClick={dismiss}>Cancel</Button>
        <Button type="submit" busy={mutation.isPending} variant={mode === 'status' && branch?.active ? 'destructive' : 'primary'}>
          {mode === 'status' ? status : 'Save branch'}
        </Button>
      </div>
    </form>}
  </Dialog>
}

function Details({ id, ...props }: Props & { id: number }) {
  const query = useDirectoryQuery('/branches/' + id, branchSchema)
  if (!query.isSuccess) return <Dialog title="Branch details" onDismiss={props.close}>
    <Results query={query}>{() => null}</Results>
  </Dialog>
  return <BranchDialog branch={query.data} {...props} />
}

export default function Branches() {
  const directory = useDirectory('code')
  const query = useDirectoryQuery('/branches', branchPage, directory.params)
  const [selected, select] = useState<number | 'create'>()
  const actions = { close: () => select(undefined), saved: directory.saved }
  return <>
    <Heading title="Branches" description="Manage academic departments and availability for student onboarding.">
      <Button onClick={() => select('create')}><Plus size={17} />Add branch</Button>
    </Heading>
    <Card>
      <FilterBar placeholder="Search code or name" sort={{ code: 'code', name: 'name', active: 'status', createdAt: 'created', updatedAt: 'updated', id: 'ID' }}
        apply={directory.setParams} refresh={query.refetch} fetching={query.isFetching}>
        <Select aria-label="Branch status" name="active">
          <option value="">All statuses</option><option value="true">Active</option><option value="false">Inactive</option>
        </Select>
      </FilterBar>
      <Results query={query}>{data =>
        <DirectoryTable caption="Branches" columns={['Code', 'Branch name', 'Status', 'Last updated', 'Actions']}
          result={data} page={directory.page} row={branch =>
            <tr key={branch.id} className="hover:bg-muted/50">
              <td><button className="rounded-lg bg-secondary px-2 py-1 font-semibold text-secondary-foreground hover:underline"
                onClick={() => select(branch.id)}>{branch.code}</button></td>
              <td className="max-w-sm whitespace-normal break-words font-medium">{branch.name}</td>
              <td><Badge tone={branch.active ? 'success' : 'neutral'}>{branch.active ? 'Active' : 'Inactive'}</Badge></td>
              <td>{new Date(branch.updatedAt).toLocaleDateString()}</td>
              <td className="text-right"><Button compact variant="outline" aria-label={'Manage ' + branch.code}
                onClick={() => select(branch.id)}>Manage</Button></td>
            </tr>} />}</Results>
    </Card>
    {selected === 'create' && <BranchDialog {...actions} />}
    {typeof selected === 'number' && <Details id={selected} {...actions} />}
    {directory.toast}
  </>
}
