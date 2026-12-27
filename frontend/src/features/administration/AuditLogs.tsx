import { useState } from 'react'
import { useSearchParams } from 'react-router'
import { z } from 'zod'
import { Button } from '@/components/ui/button'
import { Dialog } from '@/components/ui/dialog'
import { Input, Select } from '@/components/ui/field'
import { DirectoryTable, Heading, pageOf, Results, useDirectoryQuery } from '@/components/shared/directory'

const summary = z.object({ id: z.number(), actorId: z.number().nullish(), actorEmail: z.string().nullish(),
  actorType: z.string(), action: z.string(), entityType: z.string(), entityId: z.number(), createdAt: z.string() })
const options = z.object({ actions: z.array(z.string()), entityTypes: z.array(z.string()), actorTypes: z.array(z.string()) })
const detail = summary.extend({ details: z.record(z.string(), z.unknown()), reason: z.string().nullish() })
const ist = new Intl.DateTimeFormat('en-IN', { timeZone: 'Asia/Kolkata', dateStyle: 'medium', timeStyle: 'medium' })
const time = (value: string) => ist.format(new Date(value))
const defaults = { page: 0, size: 10, direction: 'desc' }
const label = (value: string) => value.replaceAll('_', ' ').replace(/([a-z])([A-Z])/g, '$1 $2')

export default function AuditLogs() {
  const [search, setSearch] = useSearchParams()
  const actor = search.get('actorId') ?? ''
  return <LogDirectory key={actor} actor={/^[1-9]\d{0,17}$/.test(actor) ? actor : ''} clear={() => setSearch({}, { replace: true })} />
}

function LogDirectory({ actor, clear }: { actor: string; clear: () => void }) {
  const [params, apply] = useState<Record<string, string | number>>(actor ? { ...defaults, actorId: actor } : defaults)
  const [error, warn] = useState('')
  const [id, select] = useState<number>()
  const choices = useDirectoryQuery('/audit-logs/options', options)
  const query = useDirectoryQuery('/audit-logs', pageOf(summary), params)
  return <>
    <Heading title="Audit logs" description="Read-only activity history. Dates and event times use India Standard Time.">
      <Button variant="outline" disabled={query.isFetching} onClick={() => { void query.refetch(); void choices.refetch() }}>Refresh</Button>
    </Heading>
    <section className="rounded-xl border bg-card">
      <Results query={choices}>{data =>
        <form className="grid gap-3 border-b p-4 text-sm sm:grid-cols-2 lg:grid-cols-4 [&_label]:grid [&_label]:min-w-0 [&_label]:gap-1"
          onReset={() => { warn(''); apply(defaults); clear() }}
          onSubmit={event => {
            event.preventDefault()
            const next: Record<string,string> = {}
            new FormData(event.currentTarget).forEach((value,key) => {
              if (typeof value === 'string' && value.trim()) next[key] = value.trim()
            })
            if (next.entityId && !next.entityType) return warn('Choose an entity type for this entity ID.')
            if (next.fromDate && next.toDate && next.fromDate > next.toDate) return warn('Start date must not exceed end date.')
            warn('')
            apply({ ...defaults, ...next })
          }}>
          <label>Search<Input type="search" name="search" placeholder="Actor email or action" maxLength={255} /></label>
          <label>Actor ID<Input name="actorId" type="number" min="1" defaultValue={actor} /></label>
          <label>Actor type<Select name="actorType"><option value="">All actors</option>{data.actorTypes.map(v => <option key={v}>{v}</option>)}</Select></label>
          <label>Action<Select name="action"><option value="">All actions</option>{data.actions.map(v => <option key={v} value={v}>{label(v)}</option>)}</Select></label>
          <label>Entity type<Select name="entityType"><option value="">All entities</option>{data.entityTypes.map(v => <option key={v}>{v}</option>)}</Select></label>
          <label>Entity ID<Input name="entityId" type="number" min="1" /></label>
          <label>From (IST)<Input type="date" name="fromDate" min="0001-01-01" max="9999-12-31" /></label>
          <label>Through (IST)<Input type="date" name="toDate" min="0001-01-01" max="9999-12-31" /></label>
          <label>Order<Select name="direction"><option value="desc">Newest first</option><option value="asc">Oldest first</option></Select></label>
          <label>Rows per page<Select name="size">{[10,20,50,100].map(n => <option key={n}>{n}</option>)}</Select></label>
          <div className="flex items-end gap-2"><Button type="submit">Apply</Button><Button variant="ghost" type="reset">Reset</Button></div>
          {error && <p role="alert" className="col-span-full text-destructive">{error}</p>}
        </form>}</Results>
      <Results query={query}>{result => <DirectoryTable caption="Audit events" result={result}
        page={page => apply({ ...params, page })} columns={['Time (IST)','Actor','Action','Entity','Details']}
        row={item => <tr key={item.id}><td>{time(item.createdAt)}</td><td>{item.actorEmail ?? item.actorType}</td>
          <td>{label(item.action)}</td><td>{item.entityType} #{item.entityId}</td>
          <td className="text-right"><Button compact variant="outline" onClick={() => select(item.id)}>View event</Button></td></tr>} />}</Results>
    </section>
    {id !== undefined && <EventDialog id={id} close={() => select(undefined)} />}
  </>
}

function EventDialog({ id, close }: { id: number; close: () => void }) {
  const query = useDirectoryQuery('/audit-logs/' + id, detail)
  return <Dialog title={'Audit event #' + id} onDismiss={close}>
    <Results query={query}>{event => <div className="grid gap-3 break-words text-sm">
      <strong>{event.action}</strong><p>{time(event.createdAt)} IST</p>
      <p>Actor · {event.actorType} {event.actorId != null && '#' + event.actorId} {event.actorEmail}</p>
      <p>Entity · {event.entityType} #{event.entityId}</p>
      {event.reason && <p>Reason · {event.reason}</p>}
      <Facts value={event.details} />
    </div>}</Results>
  </Dialog>
}

// Match the server's AuditDetails projection. Never dump raw event JSON into the dialog.
const fields = new Set(('studentId branchCode batchYear cgpa backlogs verified verifiedByUserId verifiedAt id code name active createdAt updatedAt ' +
  'websiteHost websiteChanged userId companyId designation companyName jobRole driveType ctcLpa minCgpa maxBacklogs apply2nMinus1Rule deadline ' +
  'status acceptingApplications createdByUserId updatedByUserId driveId appliedAt withdrawnAt roundId result seqNo scheduledAt startedAt completedAt ' +
  'participants applicationId offerType monthlyStipend offeredAt responseDeadline respondedAt expiredAt joiningDate report searchApplied sortBy direction ' +
  'previous updated now branchId highestOfferLpa published branchAllowed applicationStatus').split(' '))
const groups = new Set(['previous','updated','round','filters','eligibility','student','drive'])
function Facts({ value }: { value: Record<string, unknown> }) {
  const rows = Object.entries(value).map(([key, item]) => {
    if (groups.has(key) && item && typeof item === 'object' && !Array.isArray(item)) {
      return <div key={key}><h3 className="mb-1 font-semibold capitalize">{key}</h3><Facts value={item as Record<string, unknown>} /></div>
    }
    if (key === 'changes' && Array.isArray(item)) {
      return item.map((change, index) => change && typeof change === 'object' ? <Facts key={index} value={change} /> : null)
    }
    if ((key === 'branchCodes' || key === 'recruiterIds') && Array.isArray(item)) {
      item = item.filter(v => typeof v === 'string' || typeof v === 'number').join(', ') || 'None'
    } else if (!fields.has(key) || !['string','number','boolean'].includes(typeof item)) return null
    return <div key={key} className="flex flex-wrap justify-between gap-2">
      <span className="capitalize text-muted-foreground">{label(key)}</span><span>{String(item)}</span></div>
  }).filter(Boolean)
  return <div className="grid min-w-0 gap-2 rounded-lg border p-3">{rows.length ? rows : 'No additional details available.'}</div>
}
