import { useSearchParams } from 'react-router'
import { Results, useDirectoryQuery } from '@/components/shared/directory'
import { Badge } from '@/components/ui/badge'
import { Dialog } from '@/components/ui/dialog'
import { time } from '@/features/offers/data'
import { ApplicationList } from './Applications'
import { history, me } from './data'

export default function Rounds() {
  const [params, set] = useSearchParams()
  const id = params.get('id')
  return <>
    <ApplicationList rounds />
    {id && /^[1-9]\d*$/.test(id) && Number.isSafeInteger(Number(id)) &&
      <Timeline id={id} close={() => set({}, { replace: true })} />}
  </>
}

function Timeline({ id, close }: { id: string; close: () => void }) {
  const query = useDirectoryQuery(me + '/applications/' + id + '/rounds', history)
  return <Dialog title={'Rounds · Application #' + id} onDismiss={close}>
    <Results query={query}>{items => <div className="grid gap-4 text-sm">
      {!items.length && <p>No rounds have started for this application.</p>}
      <ol aria-label="Round timeline" className="ml-2 grid gap-4 border-l pl-5">
      {[...items].sort((a,b) => a.round.seqNo - b.round.seqNo).map(({ round, result }) => <li key={round.id} className="relative">
        <span className="timeline-dot" />
        <article className="grid gap-2 break-words rounded-xl border bg-muted p-4">
        <h3 className="font-semibold">{round.seqNo}. {round.name}</h3>
        {round.scheduledAt && <p>{time(round.scheduledAt)}</p>}
        <p>{round.venue}</p>
        <p className="whitespace-pre-wrap">{round.instructions}</p>
        <div>{round.status === 'COMPLETED' && result
          ? <Badge tone={result === 'PASSED' ? 'success' : 'danger'}>{result}</Badge>
          : <Badge tone="info">Awaiting publication</Badge>}</div>
      </article></li>)}
      </ol>
    </div>}</Results>
  </Dialog>
}
