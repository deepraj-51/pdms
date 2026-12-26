import { useState } from 'react'
import { useIsMutating, useMutation, useQueryClient } from '@tanstack/react-query'
import { CheckCircle2, Mail, Pencil, Plus, Upload } from 'lucide-react'
import { api } from '@/api/client'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card } from '@/components/ui/card'
import { Dialog } from '@/components/ui/dialog'
import { Input, Select } from '@/components/ui/field'
import { DirectoryTable, Failure, FilterBar, Heading, Results, useDirectory, useDirectoryQuery } from '@/components/shared/directory'
import { options } from '@/features/branches/data'
import { studentPage, studentSchema, type Student } from './data'
import { StudentForm } from './StudentForm'
import { ImportStudents } from './ImportStudents'

function Verification({ student }: { student: Student }) {
  return <Badge tone={student.verified ? 'success' : 'warning'}>{student.verified ? 'Verified' : 'Unverified'}</Badge>
}

type Props = { close: () => void; saved: (text: string) => void }

function StudentDetails({ id, close, saved }: Props & { id: number }) {
  const query = useDirectoryQuery('/students/' + id, studentSchema)
  const client = useQueryClient()
  const [mode, setMode] = useState<'view' | 'edit' | 'verify' | 'invite'>('view')
  const editing = useIsMutating({ mutationKey: ['student-save'] }) > 0
  const back = () => { action.reset(); setMode('view') }
  const updated = (student: Student) => {
    client.setQueryData(['directory', '/students/' + id, {}], student)
    saved(mode === 'verify' ? 'Student verified' : 'Academics saved')
    back()
  }
  const action = useMutation({
    retry: false,
    mutationFn: async (student: Student) => {
      if (mode === 'invite') {
        await api.post('/auth/invitations/' + student.userId)
        return null
      }
      return studentSchema.parse((await api.put('/students/' + student.id + '/verification')).data)
    },
    onSuccess: result => {
      if (result) updated(result)
      else { saved('Invitation sent'); close() }
    },
  })
  const titles = { view: 'Student profile', edit: 'Edit academics', verify: 'Verify student', invite: 'Send invitation' }
  return <Dialog title={titles[mode]} onDismiss={() => { if (!action.isPending && !editing) close() }}>
    <Results query={query}>{student => {
      const canInvite = student.active && !student.passwordConfigured
      if (mode === 'edit') return <StudentForm student={student} close={back} done={updated} />
      return <div className="grid gap-4">
        <div className="break-words">
          <h3 className="text-lg font-semibold">{student.fullName}</h3>
          <p className="break-all text-sm text-muted-foreground">{student.rollNo} · {student.email}</p>
        </div>
        <dl className="grid grid-cols-2 gap-3 rounded-xl bg-muted p-4 text-sm">
          {Object.entries({
            Branch: student.branchCode + ' · ' + student.branchName, Batch: student.batchYear,
            CGPA: student.cgpa.toFixed(2), Backlogs: student.backlogs, 'Profile ID': student.id, 'Account ID': student.userId,
            Account: student.active ? 'Active' : 'Inactive', Password: student.passwordConfigured ? 'Configured' : 'Not set',
          }).map(([label, value]) => <div key={label}>
            <dt className="text-xs text-muted-foreground">{label}</dt><dd className="break-words font-semibold">{value}</dd>
          </div>)}
        </dl>
        <div className="flex flex-wrap items-center gap-2"><Verification student={student} />
          {student.verifiedAt && <time className="text-xs text-muted-foreground" dateTime={student.verifiedAt}>
            {new Date(student.verifiedAt).toLocaleString()}
          </time>}
        </div>
        {mode === 'view' ? <div className="flex flex-wrap gap-2">
          <Button variant="outline" onClick={() => setMode('edit')}><Pencil size={15} />Edit academics</Button>
          {!student.verified && <Button onClick={() => setMode('verify')}><CheckCircle2 size={16} />Verify</Button>}
          {canInvite && <Button variant="secondary" onClick={() => setMode('invite')}><Mail size={16} />Send invitation</Button>}
        </div> : <>
          <p className="text-sm">{mode === 'verify' ? 'Confirm you have checked the academic details above. This verification will be logged.'
            : 'Send a password setup email to the address above? A new invitation replaces any previous unused code.'}</p>
          <Failure error={action.error} />
          <div className="flex justify-end gap-2">
            <Button variant="outline" onClick={back} disabled={action.isPending}>Cancel</Button>
            <Button busy={action.isPending} disabled={mode === 'verify' ? student.verified : !canInvite}
              onClick={() => action.mutate(student)}>{mode === 'verify' ? 'Confirm verification' : 'Send email'}</Button>
          </div>
        </>}
      </div>
    }}</Results>
  </Dialog>
}

export default function Students() {
  const directory = useDirectory('fullName')
  const query = useDirectoryQuery('/students', studentPage, directory.params)
  const branches = useDirectoryQuery('/branches/options', options)
  const [selected, select] = useState<number | 'create' | 'import'>()
  const editing = useIsMutating({ mutationKey: ['student-save'] }) > 0
  const close = () => select(undefined)
  return <>
    <Heading title="Students" description="Manage student profiles, academic verification and invitations.">
      <Button variant="outline" onClick={() => select('import')}><Upload size={16} />Import CSV</Button>
      <Button onClick={() => select('create')}><Plus size={17} />Add student</Button>
    </Heading>
    <Card>
      <FilterBar placeholder="Search name or roll number"
        sort={{ fullName: 'name', rollNo: 'roll number', cgpa: 'CGPA', batchYear: 'batch', backlogs: 'backlogs', id: 'ID' }}
        apply={directory.setParams} refresh={query.refetch} fetching={query.isFetching}>
        <div className="w-36">
          <Input list="branch-codes" name="branchCode" aria-label="Branch code" placeholder="Branch code" maxLength={20} />
          <datalist id="branch-codes">{branches.data?.map(item => <option key={item.code} value={item.code}>{item.name}</option>)}</datalist>
        </div>
        <div className="w-32"><Input name="batchYear" type="number" aria-label="Batch year" min={2000} max={2200} placeholder="Batch year" /></div>
        <Select aria-label="Verification" name="verified">
          <option value="">All statuses</option><option value="true">Verified</option><option value="false">Unverified</option>
        </Select>
      </FilterBar>
      <Results query={query}>{data =>
        <DirectoryTable caption="Students" columns={['Student', 'Roll number', 'Branch', 'Batch', 'CGPA', 'Backlogs', 'Verification', 'Actions']}
          result={data} page={directory.page} row={student =>
            <tr key={student.id} className="hover:bg-muted/50">
              <td className="max-w-60"><button className="block max-w-full truncate text-left font-semibold hover:text-primary hover:underline"
                title={student.fullName} onClick={() => select(student.id)}>{student.fullName}</button>
                <p className="truncate text-xs text-muted-foreground" title={student.email}>{student.email}</p></td>
              <td>{student.rollNo}</td><td>{student.branchCode}</td><td>{student.batchYear}</td>
              <td>{student.cgpa.toFixed(2)}</td><td>{student.backlogs}</td><td><Verification student={student} /></td>
              <td className="text-right"><Button compact variant="secondary" aria-label={'View ' + student.fullName}
                onClick={() => select(student.id)}>View</Button></td>
            </tr>} />}</Results>
    </Card>
    {selected === 'create' && <Dialog title="Add student" onDismiss={() => { if (!editing) close() }}>
      <StudentForm close={close} done={student => { directory.saved('Student profile created'); select(student.id) }} />
    </Dialog>}
    {selected === 'import' && <ImportStudents close={close} saved={directory.saved} />}
    {typeof selected === 'number' && <StudentDetails id={selected} close={close} saved={directory.saved} />}
    {directory.toast}
  </>
}
