import { useState } from 'react'
import { useMutation } from '@tanstack/react-query'
import { api } from '@/api/client'
import { Button } from '@/components/ui/button'
import { Field, Input, Select } from '@/components/ui/field'
import { Failure, Results, useDirectoryQuery } from '@/components/shared/directory'
import { Pagination } from '@/components/shared/Pagination'
import { options } from '@/features/branches/data'
import { account, accounts, studentSchema, type Account, type Student } from './data'

function AccountPicker({ choose }: { choose: (record: Account) => void }) {
  const [search, setSearch] = useState('')
  const [page, setPage] = useState(0)
  const query = useDirectoryQuery('/users', accounts, {
    role: 'STUDENT', active: true, profileConfigured: false, page, size: 5,
    ...(search.trim() ? { search: search.trim() } : {}),
  })
  return <div className="grid gap-3">
    <p className="text-sm text-muted-foreground">Select an active student account without a profile. Confirm the email before linking.</p>
    <Input type="search" aria-label="Search account email" maxLength={255} placeholder="Search account email"
      value={search} onChange={event => { setSearch(event.target.value); setPage(0) }} />
    <Results query={query}>{data => <>
      {!data.content.length && <p>No matching accounts.</p>}
      {data.content.map(record =>
        <Button key={record.id} variant="outline" className="justify-start break-all text-left" onClick={() => choose(record)}>
          {record.email}
        </Button>)}
      {data.totalElements > data.size && <Pagination {...data} onPageChange={setPage} />}
    </>}</Results>
  </div>
}

export function StudentForm({ student, close, done }: {
  student?: Student; close: () => void; done: (student: Student) => void
}) {
  const [existing, setExisting] = useState(false)
  const [linked, link] = useState<Account>()
  const [created, setCreated] = useState(false)
  const branches = useDirectoryQuery('/branches/options', options)
  const save = useMutation({
    mutationKey: ['student-save'],
    mutationFn: async (form: FormData) => {
      const value = (key: string) => String(form.get(key) ?? '').trim()
      const academics = {
        branchCode: value('branchCode'), batchYear: Number(value('batchYear')),
        cgpa: Number(value('cgpa')), backlogs: Number(value('backlogs')),
      }
      if (student) {
        const response = await api.put('/students/' + student.id + '/academics', academics)
        return studentSchema.parse(response.data)
      }
      let target = linked
      if (!target) {
        const response = await api.post('/users', { email: value('email'), role: 'STUDENT' })
        target = account.parse(response.data)
        link(target)
        setCreated(true)
      }
      const response = await api.post('/students', {
        ...academics, userId: target.id, fullName: value('fullName'), rollNo: value('rollNo'),
      })
      return studentSchema.parse(response.data)
    },
    onSuccess: student => done(student),
    retry: false,
  })
  return <>
    {!student && !linked && <div className="mb-4 flex gap-2">
      {[false, true].map(flag =>
        <Button key={String(flag)} compact aria-pressed={existing === flag} variant={existing === flag ? 'secondary' : 'outline'}
          disabled={save.isPending} onClick={() => { setExisting(flag); save.reset() }}>
          {flag ? 'Existing account' : 'New account'}
        </Button>)}
    </div>}
    {existing && !linked ? <AccountPicker choose={link} /> :
      <form className="grid gap-4" onSubmit={event => {
        event.preventDefault()
        save.mutate(new FormData(event.currentTarget))
      }}>
        <fieldset disabled={save.isPending} className="grid min-w-0 gap-4">
          {student ? <p className="break-words text-sm font-medium">{student.fullName} · {student.rollNo}</p> :
            <>
              {linked ? <div className="break-all rounded-lg bg-muted p-3 text-sm">
                {created ? 'Account created' : 'Selected account'} · {linked.email}
                {!created && <Button compact variant="ghost" onClick={() => { link(undefined); save.reset() }}>Change</Button>}
              </div> :
                <Field label="Student email">{p => <Input {...p} type="email" required maxLength={255} name="email" />}</Field>}
              <Field label="Full name">{p => <Input {...p} name="fullName" required pattern=".*\S.*" maxLength={150} />}</Field>
              <Field label="Roll number">{p => <Input {...p} name="rollNo" required pattern=".*\S.*" maxLength={40} />}</Field>
            </>}
          <Results query={branches}>{items =>
            <Field label="Branch">{p =>
              <Select {...p} name="branchCode" required defaultValue={student?.branchCode ?? ''}>
                <option value="">Select an active branch</option>
                {student && !items.some(item => item.code === student.branchCode) &&
                  <option value={student.branchCode}>{student.branchCode} (inactive, current)</option>}
                {items.map(item => <option value={item.code} key={item.code}>{item.code} · {item.name}</option>)}
              </Select>}
            </Field>}
          </Results>
          {branches.isSuccess && !branches.data.length && !student &&
            <p role="alert">Activate a branch before creating students.</p>}
          <div className="grid grid-cols-3 gap-2">
            <Field label="Batch year">{p => <Input {...p} name="batchYear" type="number" required min={2000} max={2200} defaultValue={student?.batchYear} />}</Field>
            <Field label="CGPA">{p => <Input {...p} name="cgpa" type="number" required min={0} max={10} step="0.01" defaultValue={student?.cgpa} />}</Field>
            <Field label="Backlogs">{p => <Input {...p} name="backlogs" type="number" required min={0} max={2147483647} defaultValue={student?.backlogs ?? 0} />}</Field>
          </div>
        </fieldset>
        <p className="text-sm text-muted-foreground">{student
          ? 'Changing academic values resets verification. Saving identical values keeps the current status.'
          : 'New profiles start unverified. Invitations are sent separately after creation.'}</p>
        {created && save.isError && <p className="text-sm font-medium">Retry with this account. If you close the form, select Existing account to continue.</p>}
        <Failure error={save.error} />
        <div className="flex justify-end gap-2">
          <Button disabled={save.isPending} variant="outline" onClick={close}>Cancel</Button>
          <Button type="submit" disabled={!branches.isSuccess || (!student && !branches.data?.length)} busy={save.isPending}>
            {student ? 'Save academics' : 'Create profile'}
          </Button>
        </div>
      </form>}
  </>
}
