import { Link } from 'react-router'
import { BriefcaseBusiness, ClipboardList, FileCheck2, Layers } from 'lucide-react'
import { Heading, Results } from '@/components/shared/directory'
import { Button } from '@/components/ui/button'
import { time } from '@/features/offers/data'
import { useAssignments } from './data'
import { DriveLinks } from './Scope'

export default function Dashboard() {
  const query = useAssignments()
  return <>
    <Heading title="Recruiter portal" description="Hiring progress across your assigned drives.">
      <Button variant="outline" busy={query.isFetching} onClick={() => void query.refetch()}>Refresh</Button>
    </Heading>
    <Results query={query}>{d => <div className="grid gap-5">
      <section className="flex flex-wrap items-center justify-between gap-4 rounded-2xl bg-indigo-950 p-6 text-white">
        <div className="min-w-0"><h2 className="break-words text-xl font-semibold">{d.companyName}</h2>
          <p className="mt-2 text-sm text-indigo-100">Active drives {d.activeDrives} · Shortlisted {d.shortlisted} · Selected {d.selected}</p>
        </div>
        <Link to="/recruiter/company" className="rounded-lg border border-indigo-300 px-4 py-2 text-sm">Company profile</Link>
      </section>
      <div className="grid grid-cols-2 gap-3 xl:grid-cols-4">
        {([
          ['Assigned drives', d.assignedDrives, 'drives', BriefcaseBusiness],
          ['Applicants', d.totalApplicants, 'applications', ClipboardList],
          ['Pending results', d.pendingRoundResults, 'rounds', Layers],
          ['Offers issued', d.offersIssued, 'offers', FileCheck2],
        ] as const).map(([label, value, path, Icon]) => <Link key={path} to={'/recruiter/' + path}
          className="rounded-xl border bg-card p-4 hover:border-primary">
          <Icon size={18} className="mb-3 text-primary" /><strong className="block text-2xl">{value}</strong>
          <span className="text-sm text-muted-foreground">{label}</span>
        </Link>)}
      </div>
      <div className="grid gap-4 lg:grid-cols-2">
        <section className="min-w-0 rounded-xl border bg-card p-5">
          <h2 className="mb-3 font-semibold">Active selection rounds</h2>
          {!d.activeRounds.length && <p className="text-sm text-muted-foreground">No rounds in progress.</p>}
          {d.activeRounds.map(r => <Link key={r.roundId} className="block break-words border-t py-3 text-sm hover:text-primary"
            to={'/recruiter/rounds?driveId=' + r.driveId + '&roundId=' + r.roundId}>
            <strong>{r.name} · {r.jobRole}</strong>
            <p>{r.scheduledAt ? time(r.scheduledAt) : 'Time pending'}</p>
          </Link>)}
        </section>
        <section className="rounded-xl border bg-card p-5">
          <h2 className="font-semibold">Offer acceptance</h2>
          <p className="my-3 text-3xl font-semibold">{d.acceptanceRate}%</p>
          <progress className="w-full accent-primary" aria-label="Offer acceptance" max={100} value={d.acceptanceRate} />
          <p className="text-sm text-muted-foreground">{d.offersAccepted} of {d.offersIssued} offers accepted</p>
        </section>
      </div>
      <section className="min-w-0 rounded-xl border bg-card p-5">
        <div className="mb-3 flex items-center justify-between gap-2"><h2 className="font-semibold">Assigned drives</h2>
          <Link className="text-sm text-primary" to="/recruiter/drives">View all drives</Link></div>
        {!d.drives.length && <p>No drives assigned. Contact the placement office.</p>}
        {d.drives.slice(0, 5).map(item => <div className="flex flex-wrap items-center justify-between gap-2 border-t py-3" key={item.driveId}>
          <strong className="break-all text-sm">#{item.driveId} · {item.jobRole}</strong><DriveLinks id={item.driveId} />
        </div>)}
      </section>
    </div>}</Results>
  </>
}
