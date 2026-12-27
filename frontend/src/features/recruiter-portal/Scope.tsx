import { Fragment, type ReactNode } from 'react'
import { Link, useSearchParams } from 'react-router'
import { Heading, Results } from '@/components/shared/directory'
import { Select } from '@/components/ui/field'
import { Button } from '@/components/ui/button'
import { statuses } from '@/features/drives/data'
import { useAssignments, type Assigned } from './data'

export function DriveLinks({ id }: { id: number }) {
  return <div className="flex flex-wrap gap-3 text-sm font-semibold text-primary">
    {Object.entries({ applications: 'Applicants', rounds: 'Rounds', offers: 'Offers' }).map(([path, label]) =>
      <Link className="hover:underline" key={path} to={'/recruiter/' + path + '?driveId=' + id}>{label}</Link>)}
  </div>
}

export function Scope({ title, children }: { title: string; children: (drive: Assigned) => ReactNode }) {
  const query = useAssignments()
  const [params, setParams] = useSearchParams()
  const id = params.get('driveId')
  return <>
    <Heading title={title} description="Choose one of your assigned drives.">
      <Button variant="outline" busy={query.isFetching} onClick={() => void query.refetch()}>Refresh assignments</Button>
    </Heading>
    <Results query={query}>{data => {
      const drive = data.drives.find(item => String(item.driveId) === id)
      if (!data.drives.length) return <p>No drives assigned. Contact the placement office.</p>
      return <>
        <div className="mb-5 flex flex-wrap items-center justify-between gap-3 rounded-xl border bg-card p-4">
          <label className="grid w-full min-w-0 gap-1 text-sm font-medium sm:max-w-sm">
            {data.companyName}
            <Select aria-label="Assigned drive" value={drive?.driveId ?? ''}
              onChange={event => setParams(event.target.value ? { driveId: event.target.value } : {})}>
              <option value="">Select a drive</option>
              {data.drives.map(item => <option key={item.driveId} value={item.driveId}>
                #{item.driveId} · {item.jobRole} · {statuses[item.status]}
              </option>)}
            </Select>
          </label>
          {drive && <DriveLinks id={drive.driveId} />}
        </div>
        {id && !drive && <p role="alert">This drive is not assigned to your account.</p>}
        {drive && <Fragment key={drive.driveId}>{children(drive)}</Fragment>}
      </>
    }}</Results>
  </>
}
