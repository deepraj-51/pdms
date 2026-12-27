import { DirectoryTable, FilterBar, Results, useDirectory, useDirectoryQuery } from '@/components/shared/directory'
import { Input, Select } from '@/components/ui/field'
import { labels } from '@/features/applications/data'
import { applicants } from './data'
import { Scope } from './Scope'

export default function Applicants() {
  return <Scope title="Applicants">{drive => <List id={drive.driveId} />}</Scope>
}

function List({ id }: { id: number }) {
  const { params, setParams, page } = useDirectory('fullName')
  const query = useDirectoryQuery('/drives/' + id + '/applications', applicants, params)
  return <section className="min-w-0 overflow-hidden rounded-2xl border bg-card">
    <FilterBar placeholder="Name or roll number" maxSearch={255}
      sort={{ fullName: 'name', rollNo: 'roll number', status: 'status', id: 'application ID' }}
      apply={setParams} fetching={query.isFetching} refresh={() => void query.refetch()}>
      <Select name="status" aria-label="Application status"><option value="">All statuses</option>
        {Object.entries(labels).filter(([key]) => key !== 'WITHDRAWN').map(([key, label]) =>
          <option key={key} value={key}>{label}</option>)}</Select>
      <div className="w-32"><Input name="branchCode" aria-label="Branch code" placeholder="Branch code" maxLength={20} /></div>
    </FilterBar>
    <p className="border-b px-4 py-3 text-sm text-muted-foreground">Withdrawn applications are excluded.</p>
    <Results query={query}>{data => <DirectoryTable caption="Applicants" page={page} result={data}
      columns={['Applicant', 'Application ID', 'Branch', 'Batch', 'Status']}
      row={a => <tr key={a.applicationId}>
        <td className="max-w-64 break-words"><strong>{a.fullName}</strong><div>{a.rollNo}</div></td>
        <td>{a.applicationId}</td><td>{a.branchCode}</td><td>{a.batchYear}</td>
        <td className="text-right">{labels[a.status]}</td>
      </tr>} />}</Results>
  </section>
}
