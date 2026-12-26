import { useState } from 'react'
import { Results, useDirectoryQuery } from '@/components/shared/directory'
import { Pagination } from '@/components/shared/Pagination'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/field'
import { recruiters } from '@/features/recruiters/data'
import { studentPage, type Student } from '@/features/students/data'
import { decision, type Drive, type Save } from './data'

function useSearch(label: string) {
  const [search, setSearch] = useState('')
  const [page, setPage] = useState(0)
  const form = <form className="flex gap-2" onSubmit={event => {
    event.preventDefault()
    setSearch(String(new FormData(event.currentTarget).get('search')).trim())
    setPage(0)
  }}>
    <Input type="search" name="search" aria-label={label} placeholder={label} maxLength={120} />
    <Button type="submit" variant="outline">Search</Button>
  </form>
  return { form, setPage, params: { page, size: 5, ...(search && { search }) } }
}

export function Assignments({ drive, save }: { drive: Drive; save: Save }) {
  const [ids, setIds] = useState(drive.recruiterIds)
  const { form, params, setPage } = useSearch('Recruiter email')
  const query = useDirectoryQuery('/recruiters', recruiters, { ...params, companyId: drive.companyId })
  return <div className="grid gap-4 text-sm">
    <p>Only active recruiters at {drive.companyName} can be assigned. Saving replaces all assignments.</p>
    {form}
    <Results query={query}>{data => <>
      {!data.content.length && <p>No recruiters found.</p>}
      {data.content.map(person => <label key={person.id} className="flex gap-2 break-all">
        <input type="checkbox" checked={ids.includes(person.id)} onChange={event =>
          setIds(event.target.checked ? [...ids, person.id] : ids.filter(id => id !== person.id))} />
        {person.email} · #{person.id}
      </label>)}
      {data.totalElements > data.size && <Pagination {...data} onPageChange={setPage} />}
      <Button onClick={() => save('/recruiters', { recruiterIds: ids }, 'Recruiters updated')}>
        Save assignments ({ids.length})</Button>
    </>}</Results>
  </div>
}

export function Eligibility({ drive }: { drive: Drive }) {
  const [student, select] = useState<Student>()
  const { form, params, setPage } = useSearch('Name, roll number or email')
  const query = useDirectoryQuery('/students', studentPage, params)
  return <div className="grid gap-3 text-sm">
    <strong>{drive.jobRole} · {drive.companyName}</strong>
    <div hidden={!!student}>{form}</div>
    {student ? <>
      <p>{student.fullName} · {student.rollNo} · {student.branchCode} {student.batchYear}</p>
      <Decision path={`/drives/${drive.id}/students/${student.id}/eligibility`} />
      <Button variant="outline" onClick={() => select(undefined)}>Choose another student</Button>
    </> : <>
      <Results query={query}>{data => <>
        {!data.content.length && <p>No students found.</p>}
        {data.content.map(item => <Button key={item.id} variant="outline" className="justify-start break-all text-left"
          onClick={() => select(item)}>{item.fullName} · {item.rollNo}</Button>)}
        {data.totalElements > data.size && <Pagination {...data} onPageChange={setPage} />}
      </>}</Results>
    </>}
  </div>
}

function Decision({ path }: { path: string }) {
  const query = useDirectoryQuery(path, decision)
  return <Results query={query}>{data => <>
    {query.isFetching ? <p role="status">Checking eligibility…</p> :
    <div role="status" className={data.eligible ? 'rounded-lg bg-emerald-50 p-4 text-emerald-900' : 'rounded-lg bg-amber-50 p-4 text-amber-950'}>
      <strong>{data.eligible ? 'Eligible' : 'Ineligible'}</strong>
      <ul className="list-disc space-y-2 pl-4">{data.reasons.map(reason =>
        <li key={reason.code}>{reason.message}</li>)}</ul>
    </div>}
    <Button busy={query.isFetching} onClick={() => void query.refetch()}>Check again</Button>
  </>}</Results>
}
