import { useState } from 'react'
import { api } from '@/api/client'
import { DirectoryTable, FilterBar, Heading, Results, useDirectoryQuery } from '@/components/shared/directory'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Dialog } from '@/components/ui/dialog'
import { Select } from '@/components/ui/field'
import { types } from '@/features/drives/data'
import { compensation, labels, offers, offerSchema, time } from '@/features/offers/data'
import { lpa, me, summary } from './data'
import { ActionError, Facts, type DetailProps, useAction, useStudentList } from './shared'

export default function Offers() {
  const list = useStudentList('responseDeadline')
  const query = useDirectoryQuery(me + '/offers', offers, list.params)
  const placement = useDirectoryQuery(me + '/placement-summary', summary)
  return <>
    <Heading title="My offers" description="Review each package and respond before the deadline.">{null}</Heading>
    <Results query={placement}>{s => <section className="mb-5 grid gap-3 rounded-xl border bg-card p-5 text-sm">
      <h2 className="font-semibold">{s.hasAcceptedFullTimeOffer ? 'Placed' : 'Placement summary'}</h2>
      <p>{s.totalOffers} total · {s.pendingOffers} pending · {s.acceptedOffers} accepted · {s.declinedOffers} declined · {s.expiredOffers} expired</p>
      <p>Highest offered CTC {lpa(s.highestOfferedCtcLpa)} · Highest accepted CTC {lpa(s.highestAcceptedCtcLpa)}</p>
      {s.placementPolicyThresholdLpa != null && <p className="text-primary">
        For drives using the 2N−1 rule, the new CTC must exceed {lpa(s.placementPolicyThresholdLpa)}.
      </p>}
    </section>}</Results>
    <section className="min-w-0 overflow-hidden rounded-2xl border bg-card">
      <FilterBar placeholder="Company or job role" maxSearch={180}
        sort={{ responseDeadline: 'deadline', offeredAt: 'issue date', companyName: 'company', ctcLpa: 'CTC' }}
        apply={list.setParams} fetching={query.isFetching || placement.isFetching}
        refresh={() => { void query.refetch(); void placement.refetch() }}>
        <Select name="status" aria-label="Offer status"><option value="">All statuses</option>
          {Object.entries(labels).map(([key, label]) => <option key={key} value={key}>{label}</option>)}</Select>
        <Select name="offerType" aria-label="Offer type"><option value="">All types</option>
          {Object.entries(types).map(([key, label]) => <option key={key} value={key}>{label}</option>)}</Select>
      </FilterBar>
      <Results query={query}>{data => <DirectoryTable caption="Offers" result={data} page={list.page}
        columns={['Company / role', 'Package', 'Respond by', 'Status', 'Actions']}
        row={o => <tr key={o.id}>
          <td className="max-w-64 break-words"><strong>{o.companyName}</strong><div>{o.jobRole}</div></td>
          <td>{types[o.offerType]}<div>{compensation(o)}</div></td>
          <td>{time(o.responseDeadline)}</td><td>{labels[o.status]}</td>
          <td className="text-right"><Button compact variant="outline" onClick={() => list.show(o.id)}>View offer</Button></td>
        </tr>} />}</Results>
    </section>
    {list.id && <Detail key={list.id} id={list.id} close={list.close} done={list.done} />}
    {list.toast}
  </>
}

function Detail({ id, close, done }: DetailProps) {
  const path = me + '/offers/' + id
  const query = useDirectoryQuery(path, offerSchema)
  const [choice, choose] = useState<'accept' | 'decline'>()
  const action = useAction(done)
  return <Dialog title={'Offer #' + id} onDismiss={() => { if (!action.isPending) close() }}>
    <Results query={query}>{o => <div className="grid gap-4 text-sm">
      <div className="break-words"><Badge tone={o.status === 'ACCEPTED' ? 'success' : 'info'}>{labels[o.status]}</Badge>
        <h3 className="mt-2 font-semibold">{o.companyName} · {o.jobRole}</h3></div>
      <Facts fields={{ Type: types[o.offerType], Package: compensation(o), Issued: time(o.offeredAt),
        'Respond by': time(o.responseDeadline), ...(o.joiningDate && { 'Joining date': o.joiningDate }),
        ...(o.respondedAt && { Responded: time(o.respondedAt) }), ...(o.expiredAt && { Expired: time(o.expiredAt) }) }} />
      {o.remarks && <p className="whitespace-pre-wrap break-words"><strong>Remarks</strong> {o.remarks}</p>}
      {o.declineReason && <p className="whitespace-pre-wrap break-words"><strong>Decline reason</strong> {o.declineReason}</p>}
      <ActionError error={action.error} />
      {o.status === 'OFFERED' && Date.parse(o.responseDeadline) > Date.now() && !query.isFetching &&
        (choice ? <form className="grid gap-3 rounded-xl bg-muted p-4" onSubmit={event => {
          event.preventDefault()
          const reason = String(new FormData(event.currentTarget).get('reason') ?? '').trim()
          action.mutate(async () => {
            if (choice === 'accept') await api.put(path + '/accept')
            else await api.put(path + '/decline', reason ? { declineReason: reason } : {})
            return choice === 'accept' ? 'Offer accepted' : 'Offer declined'
          })
        }}>
          <p>Confirm your decision to {choice} this offer from {o.companyName}. You cannot change it afterward.</p>
          {choice === 'decline' && <label>Reason (optional)<textarea name="reason" rows={3} maxLength={1000}
            className="mt-1 w-full rounded-lg border bg-card p-2" /></label>}
          <div className="flex flex-wrap gap-2">
            <Button variant="outline" disabled={action.isPending} onClick={() => { choose(undefined); action.reset() }}>Cancel</Button>
            <Button type="submit" variant={choice === 'decline' ? 'destructive' : 'primary'} busy={action.isPending}>
              {choice === 'accept' ? 'Confirm acceptance' : 'Confirm decline'}</Button>
          </div>
        </form> : <div className="flex gap-2">
          <Button onClick={() => choose('accept')}>Accept offer</Button>
          <Button variant="outline" onClick={() => choose('decline')}>Decline offer</Button>
        </div>)}
    </div>}</Results>
  </Dialog>
}
