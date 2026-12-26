import { useState } from 'react'
import { Results, useDirectoryQuery } from '@/components/shared/directory'
import { Button } from '@/components/ui/button'
import { Input, Select } from '@/components/ui/field'
import { options } from '@/features/branches/data'
import type { CompanyChoice } from '@/features/companies/data'
import { CompanyPicker } from '@/features/recruiters/Pickers'
import { localTime, types, type Drive, type Save } from './data'

export function Draft({ drive, save }: { drive?: Drive; save: Save }) {
  const [company, choose] = useState<CompanyChoice | undefined>(
    drive && { id: drive.companyId, name: drive.companyName })
  const [picking, pick] = useState(!company)
  const [kind, setKind] = useState(drive?.driveType ?? 'FULL_TIME')
  const [error, setError] = useState('')
  const branches = useDirectoryQuery('/branches/options', options)
  const internship = kind === 'INTERNSHIP'
  return <>
    {picking && <CompanyPicker choose={item => { choose(item); pick(false) }} />}
    <form hidden={picking} onSubmit={event => {
      event.preventDefault()
      if (!company) return
      const fields = new FormData(event.currentTarget)
      const jobRole = String(fields.get('jobRole')).trim()
      const deadline = new Date(String(fields.get('deadline')))
      const branchCodes = fields.getAll('branchCodes')
      if (!jobRole) return setError('Enter a job role.')
      if (!(deadline.getTime() > Date.now())) return setError('Choose a future deadline.')
      if (!branchCodes.length) return setError('Choose at least one branch.')
      setError('')
      save('', {
        companyId: company.id, jobRole, driveType: kind, branchCodes,
        ...(!internship && { ctcLpa: Number(fields.get('ctcLpa')) }),
        batchYear: Number(fields.get('batchYear')), minCgpa: Number(fields.get('minCgpa')),
        maxBacklogs: Number(fields.get('maxBacklogs')), apply2nMinus1Rule: !internship && fields.has('rule'),
        deadline: drive && localTime(drive.deadline) === localTime(deadline.toISOString())
          ? drive.deadline : deadline.toISOString(),
      }, drive ? 'Draft updated' : 'Draft created')
    }}>
      <div className="grid gap-4 text-sm [&_label]:grid [&_label]:gap-1">
        <div className="flex items-center justify-between gap-2">
          <strong className="break-all">{company?.name}</strong>
          {!drive?.recruiterIds.length && <Button variant="outline" compact onClick={() => pick(true)}>Change company</Button>}
        </div>
        {!!drive?.recruiterIds.length && <p>Remove recruiters before changing company.</p>}
        <label>Job role<Input name="jobRole" required maxLength={180} defaultValue={drive?.jobRole} /></label>
        <label>Drive type<Select value={kind} name="driveType" onChange={event => setKind(event.target.value as Drive['driveType'])}>
          {Object.entries(types).map(([key, value]) => <option key={key} value={key}>{value}</option>)}
        </Select></label>
        {!internship && <>
          <label>CTC (LPA)<Input name="ctcLpa" type="number" min=".01" step=".01" max="99999999.99" required defaultValue={drive?.ctcLpa ?? ''} /></label>
          <label className="grid-cols-[auto_1fr] items-center"><input type="checkbox" name="rule" defaultChecked={drive?.apply2nMinus1Rule} />
            Apply 2N−1 rule</label>
          <p className="text-xs text-muted-foreground">CTC must exceed twice the highest counted offer minus 1 LPA when enabled.</p>
        </>}
        <div className="grid grid-cols-3 gap-2">
          <label>Batch year<Input name="batchYear" type="number" min="2000" max="2200" required defaultValue={drive?.batchYear} /></label>
          <label>Min CGPA<Input name="minCgpa" type="number" min="0" max="10" step=".01" required defaultValue={drive?.minCgpa} /></label>
          <label>Max backlogs<Input name="maxBacklogs" type="number" min="0" max="2147483647" required defaultValue={drive?.maxBacklogs ?? 0} /></label>
        </div>
        <label>Deadline ({Intl.DateTimeFormat().resolvedOptions().timeZone})
          <Input name="deadline" required type="datetime-local" step="1" defaultValue={drive && localTime(drive.deadline)} /></label>
        <Results query={branches}>{items => {
          const retained = drive?.branchCodes.filter(code => !items.some(item => item.code === code)) ?? []
          return <fieldset><legend className="mb-2 font-medium">Eligible branches</legend>
            <div className="grid max-h-36 gap-2 overflow-auto">
              {[...items, ...retained.map(code => ({ code, name: 'Inactive' }))].map(({ code, name }) =>
                <label key={code} className="grid-cols-[auto_1fr] items-center">
                  <input name="branchCodes" type="checkbox" value={code} defaultChecked={drive?.branchCodes.includes(code)} />
                  {code} · {name}</label>)}
              {!items.length && !retained.length && <p>Activate a branch first.</p>}
            </div>
          </fieldset>
        }}</Results>
        {error && <p role="alert" className="text-destructive">{error}</p>}
        <Button type="submit" disabled={!branches.isSuccess}>Save draft</Button>
      </div>
    </form>
  </>
}
