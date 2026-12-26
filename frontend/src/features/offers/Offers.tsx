import { useState } from 'react'
import { useMutation } from '@tanstack/react-query'
import { useSearchParams } from 'react-router'
import { api } from '@/api/client'
import { DirectoryTable, Failure, FilterBar, Heading, Results, useDirectory, useDirectoryQuery } from '@/components/shared/directory'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Dialog } from '@/components/ui/dialog'
import { Input, Select } from '@/components/ui/field'
import { Export } from '@/features/applications/Export'
import { DriveDirectory } from '@/features/drives/Drives'
import { driveSchema, statuses, types, type Drive } from '@/features/drives/data'
import { compensation, labels, offers, offerSchema, stats, time, zone, type Offer } from './data'
import { Issue } from './Issue'

const sort = { offeredAt: 'issue date', responseDeadline: 'deadline', fullName: 'name', companyName: 'company', ctcLpa: 'CTC', id: 'ID' }
const tones = { OFFERED: 'warning', ACCEPTED: 'success', DECLINED: 'danger', EXPIRED: 'neutral' } as const

export default function Offers() {
  const [params, setParams] = useSearchParams()
  const id = params.get('driveId')
  if (params.has('choose')) return <DriveDirectory choosing="offers" />
  const choose = () => setParams({ choose: 'drive' })
  if (!id || !/^[1-9]\d*$/.test(id) || !Number.isSafeInteger(Number(id))) return <Directory choose={choose} />
  return <DriveOffers key={id} id={id} choose={choose} all={() => setParams({})} />
}

function DriveOffers({ id, choose, all }: { id: string; choose: () => void; all: () => void }) {
  const drive = useDirectoryQuery('/drives/' + id, driveSchema)
  return <>
    <Button variant="ghost" className="mb-3" onClick={all}>← All offers</Button>
    <Results query={drive}>{item => <Directory drive={item} choose={choose} />}</Results>
  </>
}

function Directory({ drive, choose }: { drive?: Drive; choose: () => void }) {
  const path = drive ? '/drives/' + drive.id + '/offers' : '/offers'
  const { params, setParams, page, saved, toast } = useDirectory('offeredAt')
  const list = useDirectoryQuery(path, offers, params)
  const totals = useDirectoryQuery(path + '/stats', stats)
  const [selected, open] = useState<number | 'new'>()
  const close = () => open(undefined)
  const done = (message: string) => { saved(message); close() }
  const canIssue = drive && (drive.status === 'CLOSED' || drive.status === 'COMPLETED')
  return <>
    <Heading title="Offers" description={drive
      ? drive.companyName + ' · ' + drive.jobRole + ' · ' + statuses[drive.status] + ' · #' + drive.id
      : 'Review offers across drives or choose a drive to issue an offer.'}>
      <Button variant={drive ? 'outline' : 'primary'} onClick={choose}>{drive ? 'Change drive' : 'Choose drive'}</Button>
      {canIssue && <Button onClick={() => open('new')}>Issue offer</Button>}
    </Heading>
    {drive && !canIssue && <p className="mb-4 text-sm">Offers require a closed or completed drive.</p>}
    <Results query={totals}>{s => <section className="mb-5 grid gap-3" aria-label="Offer statistics">
      <h2 className="font-semibold">{drive ? 'Drive totals' : 'All drives'} · {s.uniqueStudentsWithOffers} students with offers · {s.uniqueStudentsWithAcceptedOffers} with acceptances</h2>
      <dl className="grid grid-cols-2 gap-2 sm:grid-cols-3 xl:grid-cols-5">
        {Object.entries({ Total: s.totalOffers, Pending: s.pending, Accepted: s.accepted, Declined: s.declined, Expired: s.expired })
          .map(([key, count]) => <div key={key} className="rounded-xl border bg-card p-4">
            <dt className="text-sm text-muted-foreground">{key}</dt><dd className="mt-1 text-2xl font-semibold">{count}</dd>
          </div>)}
      </dl>
      <p className="text-sm text-muted-foreground">Highest CTC {s.highestCtcLpa == null ? '—' : s.highestCtcLpa + ' LPA'} · Average CTC {s.averageCtcLpa == null ? '—' : s.averageCtcLpa + ' LPA'}</p>
    </section>}</Results>
    <section className="min-w-0 overflow-hidden rounded-2xl border bg-card">
      <FilterBar placeholder="Student, roll number, company or role" maxSearch={180} sort={sort} apply={setParams}
        fetching={list.isFetching || totals.isFetching} refresh={() => { void list.refetch(); void totals.refetch() }}>
        <Select name="status" aria-label="Offer status"><option value="">All statuses</option>
          {Object.entries(labels).map(([key, label]) => <option key={key} value={key}>{label}</option>)}</Select>
        <Select name="offerType" aria-label="Offer type"><option value="">All types</option>
          {Object.entries(types).map(([key, label]) => <option key={key} value={key}>{label}</option>)}</Select>
        {!drive && <div className="w-32"><Input type="number" min="1" name="companyId" aria-label="Company ID" placeholder="Company ID" /></div>}
      </FilterBar>
      <Results query={list}>{data => <>
        <div className="border-b p-4">
          <Export key={JSON.stringify(params)} path="/offers" filename="offers.csv" params={drive ? { ...params, driveId: drive.id } : params} />
        </div>
        <DirectoryTable caption="Offers" result={data} page={page}
          columns={['Student', 'Company / role', 'Package', 'Respond by', 'Status', 'Actions']}
          row={item => <tr key={item.id}>
            <td className="max-w-52 break-words"><strong>{item.fullName}</strong><div>{item.rollNo}</div></td>
            <td className="max-w-60 break-words">{item.companyName}<div>{item.jobRole}</div></td>
            <td>{types[item.offerType]}<div>{compensation(item)}</div></td>
            <td>{time(item.responseDeadline)}</td>
            <td><Badge tone={tones[item.status]}>{labels[item.status]}</Badge></td>
            <td className="text-right"><Button compact variant="outline" onClick={() => open(item.id)}>Details</Button></td>
          </tr>} />
      </>}</Results>
    </section>
    {selected === 'new' && canIssue && <Issue drive={drive} close={close} saved={done} />}
    {typeof selected === 'number' && <Detail id={selected} close={close} saved={done} />}
    {toast}
  </>
}

function Detail({ id, close, saved }: { id: number; close: () => void; saved: (message: string) => void }) {
  const path = '/offers/' + id
  const query = useDirectoryQuery(path, offerSchema)
  const [error, setError] = useState('')
  const mutation = useMutation({
    mutationFn: async (responseDeadline: string) => offerSchema.parse((await api.put(path + '/deadline', { responseDeadline })).data),
    retry: false, onSuccess: () => saved('Response deadline extended'),
  })
  return <Dialog title={'Offer #' + id} onDismiss={() => { if (!mutation.isPending) close() }}>
    <Results query={query}>{item => <div className="grid gap-4 text-sm">
      <Details item={item} />
      {item.status === 'OFFERED' && new Date(item.responseDeadline).getTime() > Date.now() &&
        <form className="grid gap-3 border-t pt-4" onSubmit={event => {
          event.preventDefault()
          const next = new Date(String(new FormData(event.currentTarget).get('deadline')))
          if (!(next.getTime() > Math.max(Date.now(), Date.parse(item.responseDeadline)))) {
            return setError('Choose a deadline later than the current deadline.')
          }
          setError('')
          mutation.mutate(next.toISOString())
        }}>
          <label>New response deadline ({zone})<Input type="datetime-local" name="deadline" required /></label>
          <p>Extending the deadline queues a notification for the student.</p>
          {error && <p role="alert">{error}</p>}
          <Failure error={mutation.error} />
          <Button type="submit" busy={mutation.isPending}>Extend deadline</Button>
        </form>}
    </div>}</Results>
  </Dialog>
}

function Details({ item }: { item: Offer }) {
  return <>
    <div className="break-words rounded-lg bg-muted p-4">
      <Badge tone={tones[item.status]}>{labels[item.status]}</Badge>
      <h3 className="mt-2 font-semibold">{item.fullName} · {item.rollNo}</h3>
      <p>{item.companyName} · {item.jobRole}</p>
    </div>
    <dl className="grid grid-cols-[auto_1fr] gap-2 [&_dd]:text-right [&_dt]:text-muted-foreground">
      <dt>Application / drive</dt><dd>#{item.applicationId} / #{item.driveId}</dd>
      <dt>Offer type</dt><dd>{types[item.offerType]}</dd>
      <dt>Package</dt><dd>{compensation(item)}</dd>
      <dt>Issued</dt><dd>{time(item.offeredAt)}</dd>
      <dt>Respond by</dt><dd>{time(item.responseDeadline)}</dd>
      {item.joiningDate && <><dt>Joining date</dt><dd>{item.joiningDate}</dd></>}
      {item.respondedAt && <><dt>Responded</dt><dd>{time(item.respondedAt)}</dd></>}
      {item.expiredAt && <><dt>Expired</dt><dd>{time(item.expiredAt)}</dd></>}
    </dl>
    {item.remarks && <p className="whitespace-pre-wrap break-words"><strong>Remarks</strong> {item.remarks}</p>}
    {item.declineReason && <p className="whitespace-pre-wrap break-words"><strong>Decline reason</strong> {item.declineReason}</p>}
  </>
}
