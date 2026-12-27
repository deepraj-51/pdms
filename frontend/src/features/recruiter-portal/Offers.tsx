import { DirectoryTable, FilterBar, Results, useDirectory, useDirectoryQuery } from '@/components/shared/directory'
import { Select } from '@/components/ui/field'
import { compensation, labels, stats, time } from '@/features/offers/data'
import { types } from '@/features/drives/data'
import { offers } from './data'
import { Scope } from './Scope'

export default function Offers() {
  return <Scope title="Offers">{drive => <List id={drive.driveId} />}</Scope>
}

function List({ id }: { id: number }) {
  const path = '/drives/' + id + '/offers'
  const { params, setParams, page } = useDirectory('responseDeadline')
  const query = useDirectoryQuery(path, offers, params)
  const totals = useDirectoryQuery(path + '/stats', stats)
  return <>
    <Results query={totals}>{s => <section aria-label="Drive offer totals" className="mb-5">
      <h2 className="mb-2 text-sm font-medium">Drive totals</h2>
      <dl className="grid grid-cols-2 gap-2 sm:grid-cols-3 xl:grid-cols-5">
        {Object.entries({ Total: s.totalOffers, Pending: s.pending, Accepted: s.accepted, Declined: s.declined,
          Expired: s.expired }).map(([label, value]) => <div key={label} className="rounded-xl border bg-card p-4">
            <dt className="text-sm text-muted-foreground">{label}</dt><dd className="text-2xl font-semibold">{value}</dd>
          </div>)}
      </dl>
      <p className="mt-2 text-sm text-muted-foreground">Highest CTC {s.highestCtcLpa == null ? '—' : s.highestCtcLpa + ' LPA'} · Average CTC {s.averageCtcLpa == null ? '—' : s.averageCtcLpa + ' LPA'}</p>
    </section>}</Results>
    <section className="min-w-0 overflow-hidden rounded-2xl border bg-card">
      <FilterBar placeholder="Name or roll number" maxSearch={180}
        sort={{ responseDeadline: 'deadline', fullName: 'name', ctcLpa: 'CTC', id: 'offer ID' }} apply={setParams}
        fetching={query.isFetching || totals.isFetching} refresh={() => { void query.refetch(); void totals.refetch() }}>
        <Select name="status" aria-label="Offer status"><option value="">All statuses</option>
          {Object.entries(labels).map(([value, label]) => <option key={value} value={value}>{label}</option>)}</Select>
      </FilterBar>
      <Results query={query}>{data => <DirectoryTable caption="Offers" page={page} result={data}
        columns={['Candidate', 'Offer ID', 'Application ID', 'Package', 'Respond by', 'Status']}
        row={o => <tr key={o.id}>
          <td className="max-w-64 break-words"><strong>{o.fullName}</strong><div>{o.rollNo}</div></td>
          <td>{o.id}</td><td>{o.applicationId}</td><td>{types[o.offerType]}<div>{compensation(o)}</div></td>
          <td>{time(o.responseDeadline)}</td><td className="text-right">{labels[o.status]}</td>
        </tr>} />}</Results>
    </section>
  </>
}
