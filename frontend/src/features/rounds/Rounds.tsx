import { useState } from 'react'
import { useSearchParams } from 'react-router'
import { api } from '@/api/client'
import { Failure, Heading, Results, useDirectoryQuery } from '@/components/shared/directory'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Dialog } from '@/components/ui/dialog'
import { Input } from '@/components/ui/field'
import { DriveDirectory } from '@/features/drives/Drives'
import { statistics } from '@/features/applications/data'
import { driveSchema, localTime, statuses, type Drive } from '@/features/drives/data'
import { plan, useRoundMutation, type Round } from './data'
import { Scoreboard } from './Scoreboard'

const states = { SCHEDULED: 'Scheduled', IN_PROGRESS: 'In progress', COMPLETED: 'Published' }
type Action = { kind: 'Add round' } | { kind: 'Edit round' | 'Delete round' | 'Start round'; round: Round }
const format = (value: string) => new Date(value).toLocaleString()

export default function Rounds() {
  const [params, setParams] = useSearchParams()
  const id = params.get('driveId')
  if (!id || !/^[1-9]\d*$/.test(id) || !Number.isSafeInteger(Number(id))) return <DriveDirectory choosing="rounds" />
  return <Workspace key={id} id={id} change={() => setParams({})} />
}

function Workspace({ id, change }: { id: string; change: () => void }) {
  const drive = useDirectoryQuery('/drives/' + id, driveSchema)
  const rounds = useDirectoryQuery('/drives/' + id + '/rounds', plan)
  return <>
    <Heading title="Selection rounds" description={'Placement drive #' + id}>
      <Button variant="outline" onClick={change}>Change drive</Button>
      <Button variant="outline" disabled={drive.isFetching || rounds.isFetching}
        onClick={() => { void drive.refetch(); void rounds.refetch() }}>Refresh plan</Button>
    </Heading>
    <Results query={drive}>{item => <Results query={rounds}>{items =>
      <Plan drive={item} items={items} />
    }</Results>}</Results>
  </>
}

function Plan({ drive, items }: { drive: Drive; items: Round[] }) {
  const [action, setAction] = useState<Action>()
  const [selected, select] = useState<number>()
  const [message, notify] = useState('')
  const ended = drive.status === 'COMPLETED' || drive.status === 'CANCELLED'
  const editable = !ended && items.every(item => item.status === 'SCHEDULED')
  const next = items.find(item => item.status !== 'COMPLETED')
  const current = items.find(item => item.id === selected)
  return <div className="grid min-w-0 gap-4">
    <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border bg-card p-5">
      <div className="min-w-0">
        <Badge tone="info">{statuses[drive.status]}</Badge>
        <h2 className="my-2 break-words text-lg font-semibold">{drive.companyName} · {drive.jobRole}</h2>
        <p className="text-sm text-muted-foreground">{ended ? 'Drive ended. Results are read-only.' :
          !editable ? 'Selection has started. The round plan is locked.' :
          drive.status !== 'CLOSED' ? 'Close applications before starting selection.' :
          'Schedule every round before starting the first one.'}</p>
      </div>
      {editable && <Button onClick={() => setAction({ kind: 'Add round' })}>Add round</Button>}
    </div>
    {message && <p role="status" className="text-sm font-medium text-emerald-800">{message}</p>}
    {!items.length && <p className="py-8 text-center text-muted-foreground">No rounds scheduled</p>}
    {items.map(item => <article key={item.id} className="min-w-0 rounded-xl border bg-card p-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h3 className="min-w-0 break-words font-semibold">{item.seqNo}. {item.name}</h3>
        <Badge tone={item.status === 'COMPLETED' ? 'success' : item.status === 'IN_PROGRESS' ? 'info' : 'neutral'}>
          {states[item.status]}</Badge>
      </div>
      <p className="mt-2 break-words text-sm">{item.scheduledAt && format(item.scheduledAt)} · {item.venue}</p>
      {item.instructions && <p className="mt-2 whitespace-pre-wrap break-words text-sm text-muted-foreground">{item.instructions}</p>}
      {item.completedAt && <p className="mt-2 text-xs">Published {format(item.completedAt)}</p>}
      <div className="mt-4 flex flex-wrap gap-2">
        {!ended && drive.status === 'CLOSED' && next === item && item.status === 'SCHEDULED' &&
          <Button onClick={() => setAction({ kind: 'Start round', round: item })}>Start round</Button>}
        {editable && <>
          <Button variant="outline" onClick={() => setAction({ kind: 'Edit round', round: item })}>Edit</Button>
          <Button variant="ghost" onClick={() => setAction({ kind: 'Delete round', round: item })}>Delete</Button>
        </>}
        {item.status !== 'SCHEDULED' && <Button variant={current === item ? 'secondary' : 'outline'}
          onClick={() => { notify(''); select(current === item ? undefined : item.id) }}>
          {current === item ? 'Hide results' : item.status === 'COMPLETED' || ended ? 'View results' : 'Manage results'}</Button>}
      </div>
      {current === item && <Scoreboard round={item} ended={ended} canPublish final={items.at(-1) === item} />}
    </article>)}
    {action && <RoundDialog action={action} driveId={drive.id} items={items}
      close={text => { notify(text); setAction(undefined) }} />}
  </div>
}

function StartPreview({ driveId, first }: { driveId: number; first: boolean }) {
  const stats = useDirectoryQuery('/drives/' + driveId + '/applications/stats', statistics)
  return <Results query={stats}>{data => {
    const expected = first ? data.applied : data.shortlisted
    return <p className={expected ? 'font-medium' : 'font-medium text-destructive'}>
      {first ? 'Applied' : 'Shortlisted'} applicants: {expected}.
      {!first && ' Only those who passed the previous round advance.'}
      {!expected && ' Starting now will create an empty roster.'}
    </p>
  }}</Results>
}

function RoundDialog({ action, driveId, items, close }: {
  action: Action; driveId: number; items: Round[]; close: (message: string) => void
}) {
  const round = 'round' in action ? action.round : undefined
  const configure = action.kind === 'Add round' || action.kind === 'Edit round'
  const [error, setError] = useState('')
  const mutation = useRoundMutation(async (body?: object) => {
    if (action.kind === 'Add round') {
      await api.post('/drives/' + driveId + '/rounds', body)
      return 'Round scheduled'
    }
    const path = '/rounds/' + action.round.id
    if (action.kind === 'Delete round') {
      await api.delete(path)
      return 'Round deleted'
    }
    if (action.kind === 'Start round') {
      await api.put(path + '/start')
      return 'Round started'
    }
    await api.put(path, body)
    return 'Round updated'
  }, close)
  return <Dialog title={action.kind} onDismiss={() => { if (!mutation.isPending) close('') }}>
    <form onSubmit={event => {
      event.preventDefault()
      if (!configure) return mutation.mutate(undefined)
      const form = new FormData(event.currentTarget)
      const name = String(form.get('name')).trim()
      const venue = String(form.get('venue')).trim()
      const seqNo = Number(form.get('seqNo'))
      const date = String(form.get('scheduledAt'))
      if (!name || !venue) return setError('Enter a round name and venue.')
      if (items.some(item => item.seqNo === seqNo && item.id !== round?.id)) return setError('Sequence already in use.')
      setError('')
      const scheduledAt = round?.scheduledAt && localTime(round.scheduledAt) === localTime(new Date(date).toISOString())
        ? round.scheduledAt : new Date(date).toISOString()
      mutation.mutate({ name, venue, seqNo, scheduledAt, instructions: String(form.get('instructions')).trim() || null })
    }}>
      <fieldset disabled={mutation.isPending} className="grid gap-4 text-sm [&_label]:grid [&_label]:gap-1">
        {configure ? <>
          <label>Round name<Input name="name" required maxLength={120} defaultValue={round?.name} /></label>
          <label>Sequence<Input type="number" min={1} max={2147483647} required name="seqNo"
            defaultValue={round?.seqNo ?? (items.at(-1)?.seqNo ?? 0) + 1} /></label>
          <label>Scheduled time ({Intl.DateTimeFormat().resolvedOptions().timeZone})
            <Input required type="datetime-local" step="1" name="scheduledAt"
              defaultValue={round?.scheduledAt ? localTime(round.scheduledAt) : ''} /></label>
          <label>Venue or meeting link<Input required name="venue" maxLength={500} defaultValue={round?.venue ?? ''} /></label>
          <label>Instructions (optional)<textarea className="rounded-lg border p-2" rows={3} name="instructions"
            maxLength={2000} defaultValue={round?.instructions ?? ''} /></label>
        </> : <>
          <strong>{round?.name}</strong>
          {action.kind === 'Start round' && <StartPreview driveId={driveId} first={items[0]?.id === round?.id} />}
          <p>{action.kind === 'Delete round' ? 'Remove this scheduled round permanently?' :
            'Starting locks the entire round plan, fixes the candidate list and queues student notifications. This cannot be undone.'}</p>
        </>}
        {error && <p role="alert">{error}</p>}
        <Failure error={mutation.error} />
        <Button type="submit" busy={mutation.isPending} variant={action.kind === 'Delete round' ? 'destructive' : 'primary'}>
          {configure ? 'Save round' : action.kind === 'Delete round' ? 'Confirm delete' : 'Confirm start'}</Button>
      </fieldset>
    </form>
  </Dialog>
}
