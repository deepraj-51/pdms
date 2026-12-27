import { Link } from 'react-router'
import { api } from '@/api/client'
import { DirectoryTable, FilterBar, Heading, Results, useDirectoryQuery } from '@/components/shared/directory'
import { Button } from '@/components/ui/button'
import { Dialog } from '@/components/ui/dialog'
import { Select } from '@/components/ui/field'
import { labels } from '@/features/applications/data'
import { time } from '@/features/offers/data'
import { application, applications, lpa, me, opportunity, type Application } from './data'
import { ActionError, ConfirmAction, Facts, type DetailProps, useAction, useStudentList } from './shared'

export default function Applications() {
  return <ApplicationList />
}

export function ApplicationList({ rounds = false }: { rounds?: boolean }) {
  const list = useStudentList('appliedAt')
  const query = useDirectoryQuery(me + '/applications', applications, list.params)
  return <>
    <Heading title={rounds ? 'Selection rounds' : 'My applications'} description={rounds
      ? 'Choose an application to see the rounds you participate in and published results.'
      : 'Review your application history and track selection progress.'}>{null}</Heading>
    <section className="min-w-0 overflow-hidden rounded-2xl border bg-card">
      <FilterBar placeholder="Company or job role" maxSearch={180} sort={{ appliedAt: 'date', status: 'status', companyName: 'company', jobRole: 'role' }}
        apply={list.setParams} fetching={query.isFetching} refresh={() => void query.refetch()}>
        <Select aria-label="Application status" name="status"><option value="">All statuses</option>
          {Object.entries(labels).map(([key, label]) => <option key={key} value={key}>{label}</option>)}</Select>
      </FilterBar>
      <Results query={query}>{data => <DirectoryTable caption="Applications" result={data} page={list.page}
        columns={['Company / role', 'Applied', 'Status', 'Actions']}
        row={a => <tr key={a.id}>
          <td className="max-w-64 break-words"><strong>{a.companyName}</strong><div>{a.jobRole}</div></td>
          <td>{time(a.appliedAt)}</td><td>{labels[a.status]}</td>
          <td className="text-right"><Button compact variant="outline" onClick={() => list.show(a.id)}>
            {rounds ? 'View rounds' : 'Details'}</Button></td>
        </tr>} />}</Results>
    </section>
    {!rounds && list.id && <Detail key={list.id} id={list.id} close={list.close} done={list.done} />}
    {list.toast}
  </>
}

function Detail({ id, close, done }: DetailProps) {
  const query = useDirectoryQuery(me + '/applications/' + id, application)
  const action = useAction(done)
  return <Dialog title={'Application #' + id} onDismiss={() => { if (!action.isPending) close() }}>
    <Results query={query}>{a => <div className="grid gap-4 text-sm">
      <strong className="break-words">{a.companyName} · {a.jobRole}</strong>
      <Facts fields={{ CTC: lpa(a.ctcLpa) }} />
      <ol aria-label="Application progress" className="ml-2 grid gap-5 border-l pl-5">
        <li className="relative"><span className="timeline-dot" />Submitted
          <div className="text-xs text-muted-foreground">{time(a.appliedAt)}</div></li>
        <li className="relative font-semibold text-primary"><span className="timeline-dot" />
          <span className="block text-xs font-normal text-muted-foreground">Current status</span>{labels[a.status]}
          {a.withdrawnAt && <div className="text-xs text-muted-foreground">{time(a.withdrawnAt)}</div>}</li>
      </ol>
      <Link className="font-semibold text-primary" to={'/student/rounds?id=' + id}>View selection rounds →</Link>
      {a.status === 'WITHDRAWN' && <Link className="font-semibold text-primary" to={'/student/drives?id=' + a.driveId}>Check eligibility to reapply →</Link>}
      {a.status === 'APPLIED' && <Withdrawal item={a} busy={action.isPending} submit={() => action.mutate(async () => {
        await api.put('/applications/' + id + '/withdraw')
        return 'Application withdrawn'
      })} />}
      <ActionError error={action.error} />
    </div>}</Results>
  </Dialog>
}

function Withdrawal({ item, busy, submit }: { item: Application; busy: boolean; submit: () => void }) {
  const query = useDirectoryQuery(me + '/drives/' + item.driveId + '/eligibility', opportunity)
  return <Results query={query}>{drive =>
    Date.parse(drive.deadline) <= Date.now() || drive.reasons.some(r => ['DRIVE_NOT_OPEN', 'DEADLINE_PASSED'].includes(r.code))
      ? <p>The withdrawal window is closed.</p>
      : <ConfirmAction label="Withdraw" busy={busy} submit={submit}>
          Withdraw from {item.companyName}? You can reapply only while the drive is open and you remain eligible.
        </ConfirmAction>
  }</Results>
}
