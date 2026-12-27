import { DirectoryTable, FilterBar, Heading, Results, useDirectory } from '@/components/shared/directory'
import { Select } from '@/components/ui/field'
import { statuses } from '@/features/drives/data'
import { useAssignments, type Assigned } from './data'
import { DriveLinks } from './Scope'

const sort = { driveId: 'drive ID', jobRole: 'role', applicants: 'applicants', selected: 'selected', offers: 'offers', accepted: 'accepted' }

export default function Drives() {
  const query = useAssignments()
  const { params, setParams, page } = useDirectory('driveId')
  const index = Number(params.page)
  const size = Number(params.size)
  const key = params.sortBy as keyof typeof sort
  const term = String(params.search ?? '').toLowerCase()
  function compare(a: Assigned, b: Assigned) {
    const order = key === 'jobRole' ? a.jobRole.localeCompare(b.jobRole) : a[key] - b[key]
    return (params.direction === 'desc' ? -order : order) || a.driveId - b.driveId
  }
  return <>
    <Heading title="Assigned drives" description="Open a drive to review applicants, record round results or track offers.">{null}</Heading>
    <section className="min-w-0 overflow-hidden rounded-2xl border bg-card">
      <FilterBar placeholder="Job role or drive ID" sort={sort} apply={setParams} fetching={query.isFetching} refresh={() => void query.refetch()}>
        <Select name="status" aria-label="Drive status"><option value="">All statuses</option>
          {Object.entries(statuses).map(([value, label]) => <option key={value} value={value}>{label}</option>)}</Select>
      </FilterBar>
      <Results query={query}>{data => {
        const rows = data.drives.filter(item => (!params.status || params.status === item.status) &&
          (item.jobRole.toLowerCase().includes(term) || String(item.driveId) === term)).sort(compare)
        return <DirectoryTable caption="Assigned drives" page={page}
          result={{ page: index, size, totalElements: rows.length, content: rows.slice(index * size, (index + 1) * size) }}
          columns={['Drive', 'Status', 'Applicants', 'Selected', 'Offers', 'Accepted', 'Actions']}
          row={item => <tr key={item.driveId}>
            <td className="max-w-64 break-words"><strong>{item.jobRole}</strong><div>#{item.driveId}</div></td>
            <td>{statuses[item.status]}</td><td>{item.applicants}</td><td>{item.selected}</td>
            <td>{item.offers}</td><td>{item.accepted}</td><td><DriveLinks id={item.driveId} /></td>
          </tr>} />
      }}</Results>
    </section>
  </>
}
