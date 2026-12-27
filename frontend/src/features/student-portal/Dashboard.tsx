import { Link } from 'react-router'
import { BriefcaseBusiness, ClipboardList, FileCheck2, Target, ChevronRight } from 'lucide-react'
import { Heading, Results, useDirectoryQuery } from '@/components/shared/directory'
import { Button } from '@/components/ui/button'
import { labels } from '@/features/applications/data'
import { time } from '@/features/offers/data'
import { dashboard, lpa } from './data'
import { Panel } from './shared'

function Entry({ title, note, to }: { title: string; note: string; to: string }) {
  return <Link to={to} className="flex items-center justify-between gap-3 border-t py-3 text-sm hover:text-primary">
    <span className="min-w-0 break-words"><strong>{title}</strong><span className="block text-muted-foreground">{note}</span></span>
    <ChevronRight size={16} className="shrink-0" />
  </Link>
}

export default function Dashboard() {
  const query = useDirectoryQuery('/dashboard/student', dashboard)
  return <>
    <Heading title="Student portal" description="Track your applications, upcoming rounds and offer deadlines.">
      <Button variant="outline" busy={query.isFetching} onClick={() => void query.refetch()}>Refresh</Button>
    </Heading>
    <Results query={query}>{d => <div className="grid gap-5">
      <section className="flex flex-wrap items-center justify-between gap-4 rounded-2xl bg-indigo-950 p-6 text-white">
        <div><p className="text-sm text-indigo-200">{d.profile.branchCode} · Class of {d.profile.batchYear}</p>
          <h2 className="mt-2 text-xl font-semibold">{d.placement.placed ? 'Placed' : 'Placement in progress'}</h2>
          <p className="mt-1 text-sm">{d.profile.verified ? 'Academics verified' : 'Verification pending. Contact the placement office before applying.'}</p>
        </div>
        <Link to="/student/profile" className="rounded-lg border border-indigo-300 px-4 py-2 text-sm">View profile</Link>
      </section>
      <div className="grid grid-cols-2 gap-3 xl:grid-cols-4">
        {([
          ['Open drives', d.opportunities.openDrives, 'drives', BriefcaseBusiness],
          ['Eligible drives', d.opportunities.eligibleDrives, 'drives?eligible=true', Target],
          ['Applications', d.applications.total, 'applications', ClipboardList],
          ['Pending offers', d.offers.pending, 'offers', FileCheck2],
        ] as const).map(([label, count, path, Icon]) => <Link key={label} to={'/student/' + path}
          className="rounded-xl border bg-card p-4 hover:border-primary">
          <Icon size={18} className="mb-3 text-primary" /><strong className="block text-2xl">{count}</strong>
          <span className="text-sm text-muted-foreground">{label}</span></Link>)}
      </div>
      <div className="grid gap-4 lg:grid-cols-2 [&_section>p]:text-sm [&_section>p]:text-muted-foreground">
        <Panel title="Offers awaiting a response">
          {d.pendingOffers.map(item => <Entry key={item.offerId} title={item.companyName}
            note={'Respond by ' + time(item.responseDeadline)} to={'/student/offers?id=' + item.offerId} />)}
          {!d.pendingOffers.length && <p>No pending offers.</p>}
          <p>{d.offers.accepted} accepted · Highest accepted CTC {lpa(d.placement.highestAcceptedCtcLpa)}</p>
        </Panel>
        <Panel title="Eligible drives closing soon">
          {d.upcomingDeadlines.map(item => <Entry key={item.driveId} title={item.companyName + ' · ' + item.jobRole}
            note={'Apply by ' + time(item.deadline)} to={'/student/drives?id=' + item.driveId} />)}
          {!d.upcomingDeadlines.length && <p>No eligible drives right now.</p>}
        </Panel>
        <Panel title="Active rounds">
          {d.participatingRounds.map(item => <Entry key={item.roundId} title={item.name + ' · ' + item.jobRole}
            note={time(item.scheduledAt)} to="/student/rounds" />)}
          {!d.participatingRounds.length && <p>No active selection rounds.</p>}
        </Panel>
        <Panel title="Recent applications">
          {d.recentApplications.map(item => <Entry key={item.applicationId} title={item.jobRole}
            note={labels[item.status] + ' · ' + time(item.updatedAt)} to={'/student/applications?id=' + item.applicationId} />)}
          {!d.recentApplications.length && <p>No applications yet.</p>}
        </Panel>
      </div>
    </div>}</Results>
  </>
}
