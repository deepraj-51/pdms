import { useState } from 'react'
import { CalendarDays, LayoutGrid, List } from 'lucide-react'
import { Pagination } from '@/components/shared/Pagination'
import { useSearchParams } from 'react-router'
import { api } from '@/api/client'
import { DirectoryTable, FilterBar, Heading, Results, useDirectoryQuery } from '@/components/shared/directory'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Dialog } from '@/components/ui/dialog'
import { Select } from '@/components/ui/field'
import { types } from '@/features/drives/data'
import { time } from '@/features/offers/data'
import { drives, lpa, me, opportunity } from './data'
import { ActionError, ConfirmAction, Facts, type DetailProps, useAction, useStudentList } from './shared'

export default function Drives() {
  const list = useStudentList('deadline')
  const [cards, setCards] = useState(true)
  const [params, setParams] = useSearchParams()
  const [initial, setInitial] = useState(params.get('eligible') === 'true')
  const [filter, setFilter] = useState(initial ? 'true' : '')
  const query = useDirectoryQuery(me + '/drives', drives, initial ? { ...list.params, eligible: true } : list.params)
  return <>
    <Heading title="Placement drives" description="Open opportunities and your current eligibility.">
      <Button variant={cards ? 'primary' : 'outline'} aria-pressed={cards} onClick={() => setCards(true)}><LayoutGrid size={16} />Cards</Button>
      <Button variant={cards ? 'outline' : 'primary'} aria-pressed={!cards} onClick={() => setCards(false)}><List size={16} />List</Button>
    </Heading>
    <section className="min-w-0 overflow-hidden rounded-2xl border bg-card">
      <FilterBar placeholder="Company or job role" maxSearch={180}
        sort={{ deadline: 'deadline', jobRole: 'role', companyName: 'company', ctcLpa: 'CTC', createdAt: 'created' }}
        apply={filters => {
          setInitial(false)
          if (params.has('eligible')) setParams({}, { replace: true })
          list.setParams(filters)
        }} onClear={() => setFilter('')}
        fetching={query.isFetching} refresh={() => void query.refetch()}>
        <Select aria-label="Eligibility" name="eligible" value={filter} onChange={event => setFilter(event.target.value)}>
          <option value="">All drives</option><option value="true">Eligible</option><option value="false">Ineligible</option>
        </Select>
      </FilterBar>
      <Results query={query}>{data => cards && data.content.length > 0 ? <>
        <div className="grid gap-4 border-b bg-background p-4 md:grid-cols-2 2xl:grid-cols-3">
          {data.content.map(d => <article key={d.driveId} className="flex min-w-0 flex-col gap-4 rounded-2xl border bg-card p-5 shadow-xs transition-colors hover:border-ring/60">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <span aria-hidden className="grid size-11 place-items-center rounded-xl bg-secondary text-lg font-bold text-secondary-foreground">{d.companyName.slice(0, 2).toUpperCase()}</span>
              <Badge tone={d.eligible ? 'success' : 'warning'}>{d.eligible ? 'Eligible' : 'Ineligible'}</Badge>
            </div>
            <div className="grow wrap-anywhere">
              <p className="text-sm font-medium text-muted-foreground">{d.companyName}</p>
              <h2 className="mt-1 text-xl font-semibold tracking-tight">{d.jobRole}</h2>
            </div>
            <p className="flex flex-wrap items-center gap-2 text-sm">{types[d.driveType]} <strong className="ml-auto text-primary">{lpa(d.ctcLpa)}</strong></p>
            <p className="flex items-center gap-2 border-t pt-4 text-xs text-muted-foreground"><CalendarDays className="shrink-0" size={16} />Closes {time(d.deadline)}</p>
            <Button variant={d.eligible ? 'primary' : 'outline'} onClick={() => list.show(d.driveId)}>Review drive</Button>
          </article>)}
        </div>
        <Pagination {...data} onPageChange={list.page} />
      </> : <DirectoryTable caption="Drives" result={data} page={list.page}
        columns={['Company / role', 'Type', 'CTC', 'Deadline', 'Eligibility', 'Actions']}
        row={d => <tr key={d.driveId}>
          <td className="max-w-64 break-words"><strong>{d.companyName}</strong><div>{d.jobRole}</div></td>
          <td>{types[d.driveType]}</td><td>{lpa(d.ctcLpa)}</td><td>{time(d.deadline)}</td>
          <td><Badge tone={d.eligible ? 'success' : 'warning'}>{d.eligible ? 'Eligible' : 'Ineligible'}</Badge></td>
          <td className="text-right"><Button compact variant="outline" onClick={() => list.show(d.driveId)}>Review drive</Button></td>
        </tr>} />}</Results>
    </section>
    {list.id && <Review key={list.id} id={list.id} close={list.close} done={list.done} />}
    {list.toast}
  </>
}

export function Review({ id, close, done }: DetailProps) {
  const query = useDirectoryQuery(me + '/drives/' + id + '/eligibility', opportunity)
  const action = useAction(done)
  return <Dialog title="Drive eligibility" onDismiss={() => { if (!action.isPending) close() }}>
    <Results query={query}>{d => <div className="grid gap-4 text-sm">
      <strong className="break-words">{d.companyName} · {d.jobRole}</strong>
      <Facts fields={{ Type: types[d.driveType], CTC: lpa(d.ctcLpa), Deadline: time(d.deadline) }} />
      {d.eligible && Date.parse(d.deadline) > Date.now() ? <>
        <p className="text-emerald-800">You meet the current eligibility requirements.</p>
        {!query.isFetching && <ConfirmAction label="Apply for drive" busy={action.isPending} submit={() => action.mutate(async () => {
          await api.post('/drives/' + id + '/applications')
          return 'Application submitted'
        })}>Submit your application for {d.jobRole} at {d.companyName}?</ConfirmAction>}
      </> : <div className="rounded-lg bg-amber-50 p-4 text-amber-950">
        <strong>Unable to apply</strong>
        <ul className="list-disc space-y-1 pl-4">{d.reasons.map(r => <li key={r.code}>{r.message}</li>)}</ul>
        {!d.reasons.length && <p>The deadline has passed.</p>}
      </div>}
      <ActionError error={action.error} />
      <Button variant="outline" busy={query.isFetching} disabled={action.isPending} onClick={() => {
        action.reset(); void query.refetch()
      }}>Check again</Button>
    </div>}</Results>
  </Dialog>
}
