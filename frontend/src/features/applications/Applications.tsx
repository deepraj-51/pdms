import { useState } from 'react'
import { useSearchParams } from 'react-router'
import { DirectoryTable, FilterBar, Heading, Results, useDirectory, useDirectoryQuery } from '@/components/shared/directory'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Dialog } from '@/components/ui/dialog'
import { Input, Select } from '@/components/ui/field'
import { DriveDirectory } from '@/features/drives/Drives'
import { driveSchema, statuses } from '@/features/drives/data'
import { applicant, applicants, labels, statistics, type Applicant } from './data'
import { Export } from './Export'

const sort = { appliedAt: 'application date', fullName: 'name', rollNo: 'roll number', cgpa: 'CGPA', status: 'status', id: 'ID' }
const tones = { APPLIED: 'info', SHORTLISTED: 'warning', SELECTED: 'success', REJECTED: 'danger', WITHDRAWN: 'neutral' } as const
const time = (value: string) => new Date(value).toLocaleString(undefined, { dateStyle: 'medium', timeStyle: 'short' })

export default function Applications() {
  const [params, setParams] = useSearchParams()
  const id = params.get('driveId')
  if (!id || !/^[1-9]\d*$/.test(id) || !Number.isSafeInteger(Number(id))) return <DriveDirectory choosing />
  return <DriveApplications key={id} id={Number(id)} change={() => setParams({})} />
}

function DriveApplications({ id, change }: { id: number; change: () => void }) {
  const drive = useDirectoryQuery('/drives/' + id, driveSchema)
  return <>
    <Heading title="Applications" description={'Placement drive #' + id}>
      <Button variant="outline" onClick={change}>Change drive</Button>
    </Heading>
    <Results query={drive}>{item => <>
      <div className="mb-5 flex flex-wrap items-center gap-3">
        <h2 className="break-all text-xl font-semibold">{item.companyName} · {item.jobRole}</h2>
        <Badge tone="neutral">{statuses[item.status]}</Badge>
      </div>
      <Directory driveId={id} />
    </>}</Results>
  </>
}

function Directory({ driveId }: { driveId: number }) {
  const path = '/drives/' + driveId + '/applications'
  const { params, setParams, page } = useDirectory('appliedAt')
  const list = useDirectoryQuery(path, applicants, params)
  const stats = useDirectoryQuery(path + '/stats', statistics)
  const [selected, select] = useState<number>()
  return <div className="grid min-w-0 gap-5">
    <Results query={stats}>{data => <section aria-label="Drive totals">
      <p className="mb-2 text-sm text-muted-foreground">Entire drive · {data.nonWithdrawnApplications} excluding withdrawals</p>
      <dl className="grid grid-cols-2 gap-2 sm:grid-cols-3 xl:grid-cols-6">
        {Object.entries({ Total: data.totalApplications, Applied: data.applied, Shortlisted: data.shortlisted,
          Selected: data.selected, Rejected: data.rejected, Withdrawn: data.withdrawn }).map(([label, count]) =>
          <div key={label} className="rounded-xl border bg-card p-4">
            <dt className="text-sm text-muted-foreground">{label}</dt>
            <dd className="mt-1 text-2xl font-semibold tabular-nums">{count}</dd>
          </div>)}
      </dl>
    </section>}</Results>
    <section className="min-w-0 overflow-hidden rounded-2xl border bg-card">
      <FilterBar placeholder="Name, roll number or email" maxSearch={255} sort={sort} apply={setParams}
        fetching={list.isFetching || stats.isFetching} refresh={() => { void list.refetch(); void stats.refetch() }}>
        <Select name="status" aria-label="Application status">
          <option value="">All statuses</option>
          {Object.entries(labels).map(([key, label]) => <option key={key} value={key}>{label}</option>)}
        </Select>
        <div className="w-32"><Input name="branchCode" maxLength={20} placeholder="Branch code" aria-label="Branch code" /></div>
      </FilterBar>
      <Results query={list}>{data => <>
        <div className="border-b p-4">
          <Export key={JSON.stringify(params)} params={params} filename={'drive-' + driveId + '-applicants.csv'} path={path}
            note={params.status ? undefined : 'Withdrawals are excluded by default. Apply the Withdrawn filter to export them.'} />
        </div>
        <DirectoryTable caption="Applicants" result={data} page={page}
          columns={['Student', 'Branch / batch', 'CGPA', 'Applied', 'Status', 'Actions']}
          row={item => <tr key={item.applicationId}>
            <td className="max-w-64 break-words"><strong>{item.fullName}</strong><div>{item.rollNo}</div></td>
            <td>{item.branchCode} · {item.batchYear}</td>
            <td>{item.cgpa}</td><td>{time(item.appliedAt)}</td>
            <td><Badge tone={tones[item.status]}>{labels[item.status]}</Badge></td>
            <td className="text-right"><Button compact variant="outline" onClick={() => select(item.applicationId)}>Details</Button></td>
          </tr>} />
      </>}</Results>
    </section>
    {selected && <Detail id={selected} close={() => select(undefined)} />}
  </div>
}

function Detail({ id, close }: { id: number; close: () => void }) {
  const query = useDirectoryQuery('/applications/' + id, applicant)
  return <Dialog title={'Application #' + id} onDismiss={close}>
    <Results query={query}>{item => <Profile item={item} />}</Results>
  </Dialog>
}

function Profile({ item }: { item: Applicant }) {
  const fields = { 'Student ID': item.studentId, 'Roll number': item.rollNo, Branch: item.branchCode, Batch: item.batchYear,
    CGPA: item.cgpa, Backlogs: item.backlogs, Applied: time(item.appliedAt),
    ...(item.withdrawnAt && { Withdrawn: time(item.withdrawnAt) }) }
  return <div className="grid gap-4">
    <div className="break-words rounded-xl bg-muted p-4">
      <Badge tone={tones[item.status]}>{labels[item.status]}</Badge>
      <h3 className="mt-2 font-semibold">{item.fullName}</h3>
      <p className="break-all text-sm">{item.email}</p>
    </div>
    <dl className="divide-y text-sm">
      {Object.entries(fields).map(([label, value]) => <div key={label} className="flex justify-between gap-3 py-2">
        <dt className="text-muted-foreground">{label}</dt><dd className="break-all text-right">{value}</dd>
      </div>)}
    </dl>
  </div>
}
