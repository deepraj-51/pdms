import { useState } from 'react'
import { DirectoryTable, FilterBar, Results, useDirectory, useDirectoryQuery } from '@/components/shared/directory'
import { Button } from '@/components/ui/button'
import { Export } from '@/features/applications/Export'
import { BranchChart } from '@/features/dashboard/Charts'
import { branchRows, companies, drives, root, students } from './data'
import { ctc, definition, Grid, Metrics, type Props, rate, ReportCard } from './Shared'

export function Branches({ scope }: Props) {
  const query = useDirectoryQuery(root + 'branches', branchRows, scope)
  return <Results query={query}>{data => {
    const total = data.reduce((n, row) => n + row.students, 0)
    const placed = data.reduce((n, row) => n + row.placed, 0)
    return <div className="grid gap-4">
      <ReportCard title="Placement overview" scope={scope} note={definition}>
        <Metrics fields={{ Students: total, Placed: placed, Unplaced: total - placed,
          'Placement rate': total ? rate(100 * placed / total) : '—' }} />
      </ReportCard>
      <BranchChart rows={data} />
      <ReportCard title="Branch comparison" note="Average CTC uses placed students only." scope={scope} csv="branches">
        <Grid title="Branch statistics" columns={['Branch', 'Students', 'Placed', 'Unplaced', 'Placement rate', 'Average CTC']}
          rows={data.map(b => [b.branchCode + ' · ' + b.branchName, b.students, b.placed, b.unplaced, rate(b.placementPercentage), ctc(b.averageCtcLpa)])} />
      </ReportCard>
    </div>
  }}</Results>
}

const rates = 'Selection rate compares selected applications with all applications. Acceptance rate compares accepted offers with issued offers.'

export function Companies({ scope }: Props) {
  const query = useDirectoryQuery(root + 'companies', companies, scope)
  return <Results query={query}>{data => <ReportCard title="Company performance" scope={scope} note={rates} csv="companies">
    <Grid title="Company statistics"
      columns={['Company', 'Drives', 'Applications', 'Selected', 'Selection rate', 'Offers', 'Accepted', 'Acceptance rate', 'Distinct hires', 'Highest offered CTC']}
      rows={data.map(c => [c.companyName, c.drives, c.applications, c.selected, rate(c.selectionRate), c.offers,
        c.accepted, rate(c.acceptanceRate), c.uniqueStudentsRecruited, ctc(c.highestOfferedCtcLpa)])} />
  </ReportCard>}</Results>
}

export function Drives({ scope }: Props) {
  const query = useDirectoryQuery(root + 'drives', drives, scope)
  return <Results query={query}>{data => <ReportCard title="Drive performance" scope={scope} note={rates} csv="drives">
    <Grid title="Drive statistics"
      columns={['Drive', 'Status', 'Applications', 'Participated', 'Shortlisted', 'Selected', 'Selection rate', 'Offers', 'Accepted', 'Acceptance rate']}
      rows={data.map(d => ['#' + d.driveId + ' · ' + d.companyName + ' · ' + d.jobRole, d.status, d.applications,
        d.participated, d.shortlisted, d.selected, rate(d.selectionRate), d.offers, d.accepted, rate(d.acceptanceRate)])} />
  </ReportCard>}</Results>
}

export function StudentList({ scope }: Props) {
  const [placed, setPlaced] = useState(true)
  return <ReportCard title="Student outcomes" note={definition} scope={scope}>
    <div className="flex gap-2 px-5 pb-4">
      {['Placed', 'Unplaced'].map((label, i) => <Button compact key={label} aria-pressed={placed === (i === 0)}
        variant={placed === (i === 0) ? 'primary' : 'outline'} onClick={() => setPlaced(i === 0)}>{label}</Button>)}
    </div>
    <Roster key={JSON.stringify([scope, placed])} scope={scope} placed={placed} />
  </ReportCard>
}

function Roster({ scope, placed }: Props & { placed: boolean }) {
  const { params, setParams, page } = useDirectory('rollNo')
  const name = placed ? 'placed' : 'unplaced'
  const path = '/reports/students/' + name
  const filters = { ...params, ...scope }
  const query = useDirectoryQuery(path, students, filters)
  return <>
    <FilterBar placeholder="Name or roll number" maxSearch={180}
      sort={{ rollNo: 'roll number', fullName: 'name', branchCode: 'branch', batchYear: 'batch', cgpa: 'CGPA',
        applications: 'applications', offers: 'offers', ...(placed && { ctcLpa: 'CTC' }) }}
      apply={setParams} refresh={() => void query.refetch()} fetching={query.isFetching} />
    <Results query={query}>{data => <>
      <div className="p-4"><Export key={JSON.stringify(filters)} params={filters} path={path} filename={name + '.csv'} /></div>
      <DirectoryTable caption={placed ? 'Placed students' : 'Unplaced students'} page={page} result={data}
        columns={['Student', 'Branch', 'Batch', 'CGPA', 'Applications', 'Offers', ...(placed ? ['Company', 'Accepted CTC'] : [])]}
        row={s => <tr key={s.studentId} className="tabular-nums [&_td:last-child]:text-right">
          <td><strong>{s.fullName}</strong><div>{s.rollNo}</div></td><td>{s.branchCode}</td><td>{s.batchYear}</td>
          <td>{s.cgpa}</td><td>{s.applications}</td><td>{s.offers}</td>
          {placed && <><td>{s.companyName ?? '—'}</td><td>{ctc(s.ctcLpa)}</td></>}
        </tr>} />
    </>}</Results>
  </>
}
