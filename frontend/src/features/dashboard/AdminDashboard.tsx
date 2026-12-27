import { useState } from 'react'
import { Link } from 'react-router'
import { z } from 'zod'
import { pageOf, useDirectoryQuery } from '@/components/shared/directory'
import { BriefcaseBusiness, CalendarDays, CircleCheckBig, FileCheck2, RefreshCw, UsersRound } from 'lucide-react'
import type { UseQueryResult } from '@tanstack/react-query'
import { errorMessage } from '@/api/client'
import { Button } from '@/components/ui/button'
import { Card } from '@/components/ui/card'
import { Select } from '@/components/ui/field'
import { EmptyState, ErrorState, LoadingState } from '@/components/shared/States'
import { BranchChart, OfferChart } from './Charts'
import { amount, number, useDashboard, type Funnel, type Scope, type Summary } from './data'

function Panel<T>({ query, children }: { query: UseQueryResult<T>; children: (data: T) => React.ReactNode }) {
  if (query.isPending) return <Card><LoadingState label="Loading placement data" /></Card>
  if (query.isError) return <Card><ErrorState message={errorMessage(query.error, 'Unable to load placement data.')}
    onRetry={() => void query.refetch()} /></Card>
  return children(query.data)
}

function Metrics({ data }: { data: Summary }) {
  const { students: s, recruitment: r, offers } = data
  const cards = [
    { label: 'Total students', icon: UsersRound, color: 'text-primary bg-secondary', value: number(s.total),
      note: number(s.verified) + ' verified · ' + number(s.unverified) + ' unverified' },
    { label: 'Placement rate', icon: CircleCheckBig, color: 'text-teal-700 bg-teal-50',
      value: s.total ? number(s.placementPercentage) + '%' : '—',
      note: number(s.placed) + ' placed · ' + number(s.unplaced) + ' unplaced' },
    { label: 'Active drives', icon: BriefcaseBusiness, color: 'text-blue-700 bg-blue-50', value: number(r.activeDrives),
      note: number(r.totalDrives) + ' total · ' + number(r.completedDrives) + ' completed' },
    { label: 'Offers issued', icon: FileCheck2, color: 'text-amber-700 bg-amber-50', value: number(offers.total),
      note: number(offers.accepted) + ' accepted · ' + number(offers.pending) + ' pending' },
  ]
  return (
    <div className="metrics grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
      {cards.map(({ label, icon: Icon, color, value, note }) =>
        <Card key={label} className="p-5 transition-colors hover:border-ring/50">
          <h2 className="flex items-center justify-between gap-2 text-sm font-medium text-muted-foreground">
            {label}<span className={`rounded-xl p-2 ${color}`}><Icon size={19} /></span>
          </h2>
          <p className="mt-1 text-4xl font-semibold tracking-tighter tabular-nums">{value}</p>
          <p className="mt-2 text-xs text-muted-foreground">{note}</p>
        </Card>)}
    </div>
  )
}

function Applications({ data }: { data: Funnel }) {
  const stages = [
    ['Applications', data.applications], ['Participated', data.participated],
    ['Shortlisted', data.shortlisted], ['Selected', data.selected],
    ['Offers issued', data.offers], ['Accepted', data.accepted],
  ] as const
  return (
    <Card className="p-5 sm:p-6">
      <h2 className="mb-4 text-lg font-semibold tracking-tight">Application progress</h2>
      {!data.applications ? <EmptyState message="No applications yet" /> :
        <ul className="space-y-3">
          {stages.map(([label, count]) =>
            <li key={label} className="flex items-center gap-3 text-sm">
              <span className="w-24 text-muted-foreground">{label}</span>
              <div className="h-2 flex-1 overflow-hidden rounded-full bg-muted">
                <div className="chart-bar h-full rounded-full bg-linear-to-r from-indigo-500 to-teal-500" style={{ width: count / data.applications * 100 + '%' }} />
              </div>
              <strong className="min-w-8 text-right tabular-nums">{number(count)}</strong>
            </li>)}
        </ul>}
    </Card>
  )
}

const date = new Intl.DateTimeFormat('en-IN', {
  day: 'numeric', month: 'short', year: 'numeric', hour: 'numeric', minute: '2-digit', timeZoneName: 'short',
})

function Deadlines({ data }: { data: Summary }) {
  return (
    <Card className="p-5 sm:p-6">
      <h2 className="text-lg font-semibold tracking-tight">Upcoming deadlines</h2>
      <p className="mt-1 text-xs text-muted-foreground">{number(data.recruitment.participatingCompanies)} participating companies · Next five open drives</p>
      {!data.upcomingDeadlines.length ? <EmptyState message="No upcoming deadlines" /> :
        <ul className="mt-3 divide-y">
          {data.upcomingDeadlines.map(item =>
            <li key={item.driveId} className="flex flex-wrap items-center gap-3 py-3">
              <CalendarDays className="text-primary" size={18} />
              <div className="min-w-0 flex-1 break-words">
                <p className="text-sm font-semibold">{item.companyName}</p>
                <p className="text-xs text-muted-foreground">{item.jobRole}</p>
              </div>
              <time className="text-xs font-medium" dateTime={item.deadline}>{date.format(new Date(item.deadline))}</time>
            </li>)}
        </ul>}
    </Card>
  )
}

function Compensation({ data }: { data: Summary['packages'] }) {
  return (
    <Card className="p-5 sm:p-6">
      <h2 className="text-lg font-semibold tracking-tight">Compensation</h2>
      <p className="mt-1 text-sm text-muted-foreground">Each placed student counts once, using their highest accepted CTC.</p>
      <dl className="mt-5 grid grid-cols-2 gap-4 md:grid-cols-4">
        {Object.entries({ Highest: data.highestCtcLpa, Average: data.averageCtcLpa,
          Median: data.medianCtcLpa, Lowest: data.lowestCtcLpa }).map(([label, value]) =>
          <div key={label}><dt className="text-xs text-muted-foreground">{label} CTC</dt>
            <dd className="mt-1 font-semibold">{amount(value, ' LPA')}</dd></div>)}
      </dl>
      <p className="mt-5 border-t pt-4 text-sm text-muted-foreground">
        {number(data.acceptedStipends)} accepted stipends · Monthly average {amount(data.averageMonthlyStipend)} · Highest {amount(data.highestMonthlyStipend)}
      </p>
    </Card>
  )
}

const events = pageOf(z.object({
  id: z.number(), action: z.string(), entityType: z.string(), entityId: z.number(), createdAt: z.string(),
}))

export default function AdminDashboard() {
  const activity = useDirectoryQuery('/audit-logs', events, { size: 4, page: 0, direction: 'desc' })
  const [scope, setScope] = useState<Scope>({})
  const { overview, progression, years, options, breakdown, refreshing, refresh } = useDashboard(scope)
  const filtered = !!(scope.batchYear || scope.branchCode)
  return (
    <div className="space-y-5">
      <section className="portal-banner flex flex-wrap items-center justify-between gap-4 rounded-2xl p-5 sm:p-6">
        <div>
          <p className="mb-2 text-[11px] font-bold tracking-[.2em] text-teal-200 uppercase">Placement office</p>
          <h1 className="text-2xl font-semibold tracking-tight sm:text-3xl">Placement dashboard</h1>
        </div>
        <nav aria-label="Quick actions" className="flex flex-wrap gap-2 text-sm font-medium">
          <Link className="rounded-lg border border-white/30 bg-white/10 px-4 py-2.5 hover:bg-white/20" to="/admin/drives">Manage drives</Link>
          <Link className="rounded-lg bg-white px-4 py-2.5 text-[#312e81] hover:bg-slate-200" to="/admin/reports">View reports →</Link>
        </nav>
      </section>
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h2 className="font-semibold">Placement overview</h2>
          <p className="mt-1 text-sm text-muted-foreground" aria-live="polite">
            {refreshing ? 'Updating…' : overview.isSuccess ? 'Overview updated ' + new Date(overview.dataUpdatedAt).toLocaleTimeString() : 'Overview unavailable'}
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <div><Select aria-label="Batch year" value={scope.batchYear ?? ''} disabled={!years.data}
            onChange={event => setScope({ ...scope, batchYear: Number(event.target.value) || undefined })}>
            <option value="">All batches</option>
            {years.data?.map(item => item.batchYear).sort((a,b) => b-a).map(year => <option key={year}>{year}</option>)}
          </Select></div>
          <div className="max-w-full"><Select aria-label="Branch" value={scope.branchCode ?? ''} disabled={!options.data}
            onChange={event => setScope({ ...scope, branchCode: event.target.value || undefined })}>
            <option value="">All branches</option>
            {options.data?.map(row => <option key={row.branchCode} value={row.branchCode} title={row.branchName}>{row.branchCode}</option>)}
          </Select></div>
          {filtered && <Button variant="ghost" onClick={() => setScope({})}>Clear filters</Button>}
          <Button aria-label="Refresh dashboard" title="Refresh dashboard" disabled={refreshing || activity.isFetching} onClick={() => { refresh(); void activity.refetch() }}>
            <RefreshCw className={refreshing ? 'motion-safe:animate-spin' : ''} size={16} />Refresh
          </Button>
        </div>
      </div>
      {(years.isError || options.isError) && <p role="alert">Some filters are unavailable. Refresh to try again.</p>}
      <Panel query={overview}>{data => <>
        <Metrics data={data} />
        {!data.students.total && <p role="status" className="text-muted-foreground">No students match this selection.</p>}
      </>}</Panel>
      <div className="grid gap-5 xl:grid-cols-[1.2fr_1fr]">
        <Panel query={breakdown}>{rows => <BranchChart rows={rows} />}</Panel>
        {overview.isSuccess && <OfferChart offers={overview.data.offers} />}
        <Panel query={progression}>{data => <Applications data={data} />}</Panel>
        {overview.isSuccess && <Deadlines data={overview.data} />}
      </div>
      {overview.isSuccess && <Compensation data={overview.data.packages} />}
      <Panel query={activity}>{data => <Card className="p-5 sm:p-6">
        <div className="mb-4 flex flex-wrap items-center justify-between gap-2">
          <h2 className="text-lg font-semibold">Recent campus activity</h2>
          <Link className="text-sm font-semibold text-primary" to="/admin/audit-logs">All audit logs →</Link>
        </div>
        <p className="mb-4 text-xs text-muted-foreground">Across all batches and branches</p>
        {!data.content.length && <EmptyState message="No activity recorded yet" />}
        <ol className="ml-1 border-l">
          {data.content.map(event => <li key={event.id} className="relative flex flex-wrap items-center justify-between gap-2 py-2 pl-5 text-sm">
            <span className="absolute -left-1 size-2 rounded-full bg-primary ring-4 ring-secondary" />
            <span className="font-medium capitalize">{event.action.toLowerCase().replaceAll('_', ' ')} · {event.entityType} #{event.entityId}</span>
            <time className="text-xs text-muted-foreground" dateTime={event.createdAt}>{date.format(new Date(event.createdAt))}</time>
          </li>)}
        </ol>
      </Card>}</Panel>
    </div>
  )
}
