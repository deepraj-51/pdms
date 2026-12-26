import { useState } from 'react'
import { useNavigate } from 'react-router'
import { useMutation } from '@tanstack/react-query'
import { Plus } from 'lucide-react'
import { api } from '@/api/client'
import { DirectoryTable, Failure, FilterBar, Heading, Results, useDirectory, useDirectoryQuery } from '@/components/shared/directory'
import { Button } from '@/components/ui/button'
import { Dialog } from '@/components/ui/dialog'
import { Input, Select } from '@/components/ui/field'
import { Draft } from './Draft'
import { Assignments, Eligibility } from './People'
import { driveSchema, drives, statuses, transitions, types, type Drive, type Save, type Status } from './data'

const sort = { deadline: 'deadline', companyName: 'company', jobRole: 'role', ctcLpa: 'CTC', createdAt: 'created', updatedAt: 'updated', id: 'ID' }
const labels = { details: 'Drive details', edit: 'Edit draft', assign: 'Manage recruiters', check: 'Check eligibility',
  OPEN: 'Publish drive', CLOSED: 'Close applications', COMPLETED: 'Complete drive', CANCELLED: 'Cancel drive' }
const warnings = {
  OPEN: 'Students will see this drive. You cannot edit the criteria after publication.',
  CLOSED: 'Applications will stop immediately. This drive cannot reopen.',
  COMPLETED: 'This ends recruitment and locks assignments. Publish all rounds first.',
  CANCELLED: 'This permanently cancels the drive and locks assignments.',
}
type View = keyof typeof labels
const time = (value: string) => new Date(value).toLocaleString(undefined, { dateStyle: 'medium', timeStyle: 'short' })

export default function Drives() {
  return <DriveDirectory />
}

export function DriveDirectory({ choosing = false }: { choosing?: boolean | 'rounds' | 'offers' }) {
  const navigate = useNavigate()
  const { params, setParams, page, saved, toast } = useDirectory('deadline')
  const query = useDirectoryQuery('/drives', drives, params)
  const [selected, open] = useState<number | 'new'>()
  const close = () => open(undefined)
  const done = (message: string) => { saved(message); close() }
  return <>
    {choosing === 'offers' ? <Heading title="Drive offers" description="Choose a closed or completed drive to issue offers.">
      <Button variant="outline" onClick={() => navigate('/admin/offers')}>All offers</Button></Heading> :
    choosing === 'rounds' ? <Heading title="Selection rounds" description="Choose a drive to plan rounds and manage results.">{null}</Heading> :
    choosing ? <Heading title="Applications" description="Choose a placement drive to review applicants and export records.">{null}</Heading> :
    <Heading title="Placement drives" description="Manage recruitment timelines, recruiter access and student eligibility.">
      <Button onClick={() => open('new')}><Plus size={16} />New drive</Button>
    </Heading>}
    <section className="min-w-0 overflow-hidden rounded-2xl border bg-card">
      <FilterBar placeholder="Company or job role" maxSearch={180} sort={sort} apply={setParams}
        fetching={query.isFetching} refresh={() => void query.refetch()}>
        <Select aria-label="Status" name="status"><option value="">All statuses</option>
          {Object.entries(statuses).map(([key, value]) => <option key={key} value={key}>{value}</option>)}</Select>
        <Select aria-label="Drive type" name="driveType"><option value="">All types</option>
          {Object.entries(types).map(([key, value]) => <option key={key} value={key}>{value}</option>)}</Select>
        <div className="w-28"><Input aria-label="Batch year" placeholder="Batch" name="batchYear" type="number" min="2000" max="2200" /></div>
        <div className="w-32"><Input aria-label="Branch code" placeholder="Branch code" name="branchCode" maxLength={20} /></div>
        <div className="w-32"><Input aria-label="Company ID" placeholder="Company ID" name="companyId" type="number" min="1" /></div>
      </FilterBar>
      <Results query={query}>{data => <DirectoryTable caption="Placement drives" result={data} page={page}
        columns={['Role / company', 'Type / CTC', 'Batch', 'Deadline', 'Status', 'Actions']}
        row={d => <tr key={d.id}>
          <td className="max-w-64 break-words"><strong>{d.jobRole}</strong><div>{d.companyName} · #{d.id}</div></td>
          <td>{types[d.driveType]}{d.ctcLpa != null && <div>{d.ctcLpa} LPA</div>}</td>
          <td>{d.batchYear}</td><td>{time(d.deadline)}</td>
          <td><span className={d.acceptingApplications ? 'font-semibold text-emerald-700' : 'font-medium'}>
            {statuses[d.status]}</span>{d.status === 'OPEN' && !d.acceptingApplications && <div>Deadline passed</div>}</td>
          <td className="text-right">{choosing
            ? <Button compact variant="outline" onClick={() => navigate('?driveId=' + d.id)}>
              {choosing === 'offers' ? 'View offers' : choosing === 'rounds' ? 'View rounds' : 'View applicants'}</Button>
            : <Button compact variant="outline" onClick={() => open(d.id)}>Manage</Button>}</td>
        </tr>} />}</Results>
    </section>
    {selected === 'new' && <Editor close={close} done={done} />}
    {typeof selected === 'number' && <Existing id={selected} close={close} done={done} />}
    {toast}
  </>
}

type Actions = { close: () => void; done: (message: string) => void }

function Existing({ id, ...actions }: Actions & { id: number }) {
  const query = useDirectoryQuery('/drives/' + id, driveSchema)
  if (!query.isSuccess) return <Dialog title="Drive details" onDismiss={actions.close}>
    <Results query={query}>{() => null}</Results>
  </Dialog>
  return <Editor drive={query.data} {...actions} />
}

function Editor({ drive, close, done }: Actions & { drive?: Drive }) {
  const [view, setView] = useState<View>('details')
  const mutation = useMutation({
    mutationFn: async ([suffix, body]: Parameters<Save>) => {
      const response = drive ? await api.put('/drives/' + drive.id + suffix, body) : await api.post('/drives', body)
      return driveSchema.parse(response.data)
    },
    onSuccess: (_, args) => done(args[2]),
    retry: false,
  })
  const save: Save = (...args) => mutation.mutate(args)
  const next = drive && transitions[drive.status].find(status => status === view)
  const back = () => { mutation.reset(); setView('details') }
  return <Dialog title={drive ? labels[view] : 'New drive'} onDismiss={() => { if (!mutation.isPending) close() }}>
    <fieldset disabled={mutation.isPending} className="grid min-w-0 gap-4">
      {drive && view !== 'details' && <Button compact variant="ghost" className="justify-self-start" onClick={back}>← Drive details</Button>}
      {(!drive || (view === 'edit' && drive.status === 'DRAFT')) && <Draft drive={drive} save={save} />}
      {drive && view === 'details' && <Details drive={drive} show={setView} />}
      {drive && view === 'assign' && <Assignments drive={drive} save={save} />}
      {drive && view === 'check' && <Eligibility drive={drive} />}
      {drive && next && next !== 'DRAFT' && <>
        <strong>{drive.companyName} · {drive.jobRole}</strong>
        <p>{warnings[next]}</p>
        <Button variant={next === 'CANCELLED' ? 'destructive' : 'primary'}
          onClick={() => save('/status', { status: next }, 'Drive status updated')}>Confirm {labels[next].toLowerCase()}</Button>
      </>}
      <Failure error={mutation.error} />
    </fieldset>
  </Dialog>
}

function Details({ drive: d, show }: { drive: Drive; show: (view: View) => void }) {
  const navigate = useNavigate()
  const actions = transitions[d.status].filter((status): status is Exclude<Status, 'DRAFT'> => status !== 'DRAFT')
  return <>
    <div className="break-words rounded-xl bg-muted p-4 text-sm">
      <p className="font-semibold text-primary">{statuses[d.status]} · #{d.id}</p>
      <h3 className="mt-1 text-lg font-semibold">{d.jobRole}</h3>
      <p>{d.companyName} · {types[d.driveType]} {d.ctcLpa != null && '· ' + d.ctcLpa + ' LPA'}</p>
    </div>
    <dl className="grid grid-cols-[auto_1fr] gap-2 text-sm [&_dd]:text-right [&_dt]:text-muted-foreground">
      <dt>Deadline</dt><dd>{time(d.deadline)}</dd>
      <dt>Applications</dt><dd>{d.acceptingApplications ? 'Accepting' : 'Not accepting'}</dd>
      <dt>Batch</dt><dd>{d.batchYear}</dd>
      <dt>Branches</dt><dd>{d.branchCodes.join(', ')}</dd>
      <dt>Minimum CGPA</dt><dd>{d.minCgpa}</dd>
      <dt>Max backlogs</dt><dd>{d.maxBacklogs}</dd>
      <dt>2N−1 rule</dt><dd>{d.driveType === 'INTERNSHIP' ? 'N/A' : d.apply2nMinus1Rule ? 'Enabled' : 'Disabled'}</dd>
      <dt>Recruiter IDs</dt><dd>{d.recruiterIds.join(', ') || 'None'}</dd>
    </dl>
    <Button onClick={() => show('check')}>Check eligibility</Button>
    <Button variant="outline" onClick={() => navigate('/admin/applications?driveId=' + d.id)}>View applicants</Button>
    <Button variant="outline" onClick={() => navigate('/admin/rounds?driveId=' + d.id)}>View rounds</Button>
    <Button variant="outline" onClick={() => navigate('/admin/offers?driveId=' + d.id)}>View offers</Button>
    {d.status === 'DRAFT' && <Button variant="outline" onClick={() => show('edit')}>Edit draft</Button>}
    {!!actions.length && <Button variant="outline" onClick={() => show('assign')}>Manage recruiters</Button>}
    {actions.map(status => <Button key={status} variant={status === 'CANCELLED' ? 'ghost' : 'secondary'}
      onClick={() => show(status)}>{labels[status]}</Button>)}
  </>
}
