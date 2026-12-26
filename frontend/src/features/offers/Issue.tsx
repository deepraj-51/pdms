import { useState } from 'react'
import { useMutation, useQuery } from '@tanstack/react-query'
import { api } from '@/api/client'
import { Failure, Results, useDirectoryQuery } from '@/components/shared/directory'
import { Pagination } from '@/components/shared/Pagination'
import { Button } from '@/components/ui/button'
import { Dialog } from '@/components/ui/dialog'
import { Input } from '@/components/ui/field'
import { applicants, type Applicant } from '@/features/applications/data'
import { localTime, types, type Drive } from '@/features/drives/data'
import { compensation, offerSchema, offers, time, zone } from './data'

type Terms = {
  ctcLpa?: number; monthlyStipend?: number; responseDeadline: string; joiningDate?: string; remarks?: string
}

function CandidatePicker({ drive, choose }: { drive: Drive; choose: (row: Applicant) => void }) {
  const [page, setPage] = useState(0)
  const [search, setSearch] = useState('')
  const query = useDirectoryQuery('/drives/' + drive.id + '/applications', applicants, {
    status: 'SELECTED', page, size: 5, sortBy: 'fullName', direction: 'asc', ...(search && { search }),
  })
  return <div className="grid gap-3">
    <p className="text-sm">Choose a selected applicant for {drive.jobRole} at {drive.companyName}.</p>
    <form className="flex gap-2" onSubmit={event => {
      event.preventDefault()
      setSearch(String(new FormData(event.currentTarget).get('search')).trim())
      setPage(0)
    }}>
      <Input type="search" name="search" aria-label="Find applicant" placeholder="Name, roll number or email" maxLength={255} />
      <Button type="submit">Search</Button>
    </form>
    <Results query={query}>{data => <>
      {!data.content.length && <p>No matching selected applicants.</p>}
      {data.content.map(row => <Button key={row.applicationId} variant="outline" className="justify-start break-all text-left"
        onClick={() => choose(row)}>{row.fullName} · {row.rollNo}</Button>)}
      {data.totalElements > data.size && <Pagination {...data} onPageChange={setPage} />}
    </>}</Results>
  </div>
}

// Roll number search is partial. Match the application ID across all matching pages.
function CheckOffer({ person, children }: { person: Applicant; children: React.ReactNode }) {
  const query = useQuery({
    queryKey: ['directory', 'existing-offer', person.applicationId],
    queryFn: async ({ signal }) => {
      for (let page = 0; ; page++) {
        const response = await api.get('/drives/' + person.driveId + '/offers', {
          signal, params: { page, size: 100, search: person.rollNo },
        })
        const data = offers.parse(response.data)
        const match = data.content.find(item => item.applicationId === person.applicationId)
        if (match) return match.id
        if (!data.content.length || (page + 1) * data.size >= data.totalElements) return null
      }
    },
    retry: false, gcTime: 0,
  })
  return <Results query={query}>{id => id ? <p role="status">Offer #{id} already issued for this application.</p> : children}</Results>
}

export function Issue({ drive, close, saved }: { drive: Drive; close: () => void; saved: (message: string) => void }) {
  const [person, choose] = useState<Applicant>()
  const [terms, review] = useState<Terms>()
  const [error, setError] = useState('')
  const mutation = useMutation({
    mutationFn: async ({ id, body }: { id: number; body: Terms }) =>
      offerSchema.parse((await api.post('/applications/' + id + '/offer', body)).data),
    onSuccess: item => saved('Offer #' + item.id + ' issued'), retry: false,
  })
  const internship = drive.driveType === 'INTERNSHIP'
  return <Dialog title={terms ? 'Review offer' : 'Issue offer'} onDismiss={() => { if (!mutation.isPending) close() }}>
    {!person ? <CandidatePicker drive={drive} choose={choose} /> :
      <fieldset disabled={mutation.isPending} className="grid min-w-0 gap-4 text-sm">
        <div className="break-words rounded-lg bg-muted p-3">
          <strong>{person.fullName} · {person.rollNo}</strong>
          <p>{drive.companyName} · {drive.jobRole}</p>
          <p>{types[drive.driveType]} · Application #{person.applicationId}</p>
        </div>
        {!terms && <Button variant="outline" onClick={() => { choose(undefined); setError(''); mutation.reset() }}>Change applicant</Button>}
        <CheckOffer person={person}>
          <form hidden={!!terms} onSubmit={event => {
            event.preventDefault()
            const form = new FormData(event.currentTarget)
            const deadline = new Date(String(form.get('deadline')))
            if (!(deadline.getTime() > Date.now())) return setError('Choose a future response deadline.')
            setError('')
            review({
              ...(!internship && { ctcLpa: Number(form.get('ctcLpa')) }),
              ...(form.get('monthlyStipend') && { monthlyStipend: Number(form.get('monthlyStipend')) }),
              responseDeadline: deadline.toISOString(),
              joiningDate: String(form.get('joiningDate')) || undefined,
              remarks: String(form.get('remarks')).trim() || undefined,
            })
          }}>
            <div className="grid gap-3 [&_label]:grid [&_label]:gap-1">
              {!internship && <label>CTC (LPA)<Input type="number" name="ctcLpa" min=".01" step=".01" max="99999999.99"
                defaultValue={drive.ctcLpa ?? ''} required /></label>}
              {drive.driveType !== 'FULL_TIME' && <label>Monthly stipend (₹, optional)
                <Input type="number" name="monthlyStipend" min=".01" max="99999999.99" step=".01" /></label>}
              <label>Response deadline ({zone})<Input type="datetime-local" required name="deadline" /></label>
              <label>Joining date (optional)<Input type="date" name="joiningDate" min={localTime(new Date().toISOString()).slice(0, 10)} /></label>
              <label>Remarks (optional)<textarea name="remarks" maxLength={2000} rows={3} className="rounded-lg border p-2" /></label>
              {error && <p role="alert">{error}</p>}
              <Button type="submit">Review offer</Button>
            </div>
          </form>
          {terms && <>
            <strong>{compensation(terms)}</strong>
            <p>Respond by {time(terms.responseDeadline)} ({zone})</p>
            {terms.joiningDate && <p>Joining date {terms.joiningDate}</p>}
            {terms.remarks && <p className="whitespace-pre-wrap break-words">{terms.remarks}</p>}
            <p>Issuing queues a student notification. Only the deadline can be extended afterward.</p>
            <Failure error={mutation.error} />
            <Button variant="outline" onClick={() => { review(undefined); mutation.reset() }}>Edit terms</Button>
            <Button busy={mutation.isPending} onClick={() => mutation.mutate({ id: person.applicationId, body: terms })}>Confirm issue</Button>
          </>}
        </CheckOffer>
      </fieldset>}
  </Dialog>
}
