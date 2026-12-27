import { useSearchParams } from 'react-router'
import { Results, useDirectoryQuery } from '@/components/shared/directory'
import { Button } from '@/components/ui/button'
import { Badge } from '@/components/ui/badge'
import { plan } from '@/features/rounds/data'
import { Scoreboard } from '@/features/rounds/Scoreboard'
import { time } from '@/features/offers/data'
import type { Assigned } from './data'
import { Scope } from './Scope'

export default function Rounds() {
  return <Scope title="Selection rounds">{drive => <Stages drive={drive} />}</Scope>
}

function Stages({ drive }: { drive: Assigned }) {
  const [params, set] = useSearchParams()
  const query = useDirectoryQuery('/drives/' + drive.driveId + '/rounds', plan)
  return <>
    <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
      <p className="text-sm text-muted-foreground">The placement office schedules rounds and publishes results.</p>
      <Button compact variant="outline" busy={query.isFetching} onClick={() => void query.refetch()}>Refresh rounds</Button>
    </div>
    <Results query={query}>{items => <div className="grid min-w-0 gap-4">
      {!items.length && <p>No rounds scheduled.</p>}
      {items.map(r => {
        const selected = params.get('roundId') === String(r.id)
        const ended = drive.status !== 'CLOSED'
        const editing = !ended && r.status === 'IN_PROGRESS'
        return <article key={r.id} className="min-w-0 rounded-xl border bg-card p-5">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <h2 className="break-all font-semibold">{r.seqNo}. {r.name}</h2>
            <Badge tone={r.status === 'COMPLETED' ? 'success' : 'info'}>
              {r.status === 'COMPLETED' ? 'Published' : r.status === 'IN_PROGRESS' ? 'In progress' : 'Scheduled'}
            </Badge>
          </div>
          <p className="my-2 break-words text-sm">{r.scheduledAt && time(r.scheduledAt)} · {r.venue}</p>
          {r.instructions && <p className="mb-3 whitespace-pre-wrap break-words text-sm text-muted-foreground">{r.instructions}</p>}
          {r.status !== 'SCHEDULED' && <>
            <Button variant={selected ? 'secondary' : 'outline'} onClick={() => {
              const next = new URLSearchParams(params)
              if (selected) next.delete('roundId')
              else next.set('roundId', String(r.id))
              set(next, { replace: true })
            }}>{selected ? 'Hide results' : editing ? 'Manage results' : 'View results'}</Button>
            {selected && <Scoreboard round={r} ended={ended} canPublish={false} />}
          </>}
        </article>
      })}
    </div>}</Results>
  </>
}
