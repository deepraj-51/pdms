import { useEffect, useRef, useState } from 'react'
import { useMutation } from '@tanstack/react-query'
import axios from 'axios'
import { api } from '@/api/client'
import { DirectoryTable, Failure, Results, useDirectoryQuery } from '@/components/shared/directory'
import { Button } from '@/components/ui/button'
import { Dialog } from '@/components/ui/dialog'
import { Input, Select } from '@/components/ui/field'
import { candidates, download, imported, outcomes, results, rowErrors, summary, useRoundMutation, type Round } from './data'

type Action = { kind: 'Publish results' } | { kind: 'Import CSV' } |
  { kind: 'Record result'; id: number; name: string; result?: string | null }

export function Scoreboard({ round, ended, final = false, canPublish }: {
  round: Round; ended: boolean; final?: boolean; canPublish: boolean
}) {
  const path = '/rounds/' + round.id
  const stats = useDirectoryQuery(path + '/stats', summary)
  const people = useDirectoryQuery(path + '/candidates', candidates)
  const scores = useDirectoryQuery(path + '/results', results)
  const [search, setSearch] = useState('')
  const [filter, setFilter] = useState('')
  const [page, setPage] = useState(0)
  const [action, open] = useState<Action>()
  const [message, notify] = useState('')
  const editing = !ended && round.status === 'IN_PROGRESS' && stats.data?.status === 'IN_PROGRESS'
  const fetching = stats.isFetching || people.isFetching || scores.isFetching
  return <section aria-label="Round results" className="mt-5 grid min-w-0 gap-4 border-t pt-4">
    <div className="flex flex-wrap gap-2">
      <Button variant="outline" compact disabled={fetching} onClick={() => {
        void stats.refetch(); void people.refetch(); void scores.refetch()
      }}>Refresh results</Button>
      <Downloads id={round.id} editing={editing} />
      {editing && <Button compact onClick={() => open({ kind: 'Import CSV' })}>Import CSV</Button>}
    </div>
    {message && <p role="status" className="text-sm font-medium text-emerald-800">{message}</p>}
    <Results query={stats}>{counts => <>
      <dl className="grid grid-cols-2 gap-2 sm:grid-cols-5">
        {Object.entries({ Candidates: counts.totalCandidates, Passed: counts.passed, Failed: counts.failed,
          Absent: counts.absent, Pending: counts.pending }).map(([key, count]) =>
          <div className="rounded-lg bg-muted p-3" key={key}>
            <dt className="text-xs">{key}</dt><dd className="text-xl font-semibold">{count}</dd>
          </div>)}
      </dl>
      <Results query={people}>{roster => <Results query={scores}>{records => {
        const map = new Map(records.map(row => [row.applicationId, row.result]))
        const matches = roster.filter(row => (!filter || filter === (map.get(row.applicationId) ?? 'PENDING')) &&
          [row.fullName, row.rollNo, String(row.applicationId)].some(value => value.toLowerCase().includes(search.trim().toLowerCase())))
        const ready = counts.readyForPublication && counts.pending === 0 && counts.totalCandidates === roster.length &&
          roster.every(row => map.get(row.applicationId))
        return <>
          <div className="flex flex-wrap gap-2 [&_input]:flex-1 [&_select]:w-auto">
            <Input type="search" value={search} placeholder="Name, roll number or application ID" aria-label="Search candidates"
              onChange={event => { setSearch(event.target.value); setPage(0) }} />
            <Select aria-label="Filter results" value={filter} onChange={event => { setFilter(event.target.value); setPage(0) }}>
              <option value="">All results</option><option value="PENDING">Pending</option>
              {outcomes.options.map(value => <option key={value}>{value}</option>)}
            </Select>
          </div>
          <DirectoryTable caption="Candidates" columns={['Candidate', 'Application ID', 'Result', 'Actions']}
            result={{ page, size: 10, totalElements: matches.length, content: matches.slice(page * 10, page * 10 + 10) }}
            page={setPage} row={row => {
              const result = map.get(row.applicationId)
              return <tr key={row.applicationId}>
                <td><strong>{row.fullName}</strong><div>{row.rollNo}</div></td>
                <td>{row.applicationId}</td><td>{result ?? 'Pending'}</td>
                <td className="text-right">{editing ? <Button compact variant="outline"
                  onClick={() => open({ kind: 'Record result', id: row.applicationId, name: row.fullName, result })}>
                  {result ? 'Edit result' : 'Record result'}</Button> : 'Read only'}</td>
              </tr>
            }} />
          {editing && !canPublish && <p className="text-sm text-muted-foreground">
            {ready ? 'All results recorded. The placement office can now publish them.' : 'Draft results remain private until the placement office publishes them.'}
          </p>}
          {editing && canPublish && <div className="flex flex-wrap items-center justify-between gap-2">
            <p className="text-sm">{ready ? 'All results recorded. Review before publishing.' : 'Record every result before publication.'}</p>
            <Button disabled={fetching || !ready} onClick={() => open({ kind: 'Publish results' })}>Publish results</Button>
          </div>}
          {editing && action && (canPublish || action.kind !== 'Publish results') && <ResultDialog action={action} path={path} final={final} count={counts.totalCandidates}
            ready={ready && !fetching} close={text => { open(undefined); notify(text) }} />}
        </>
      }}</Results>}</Results>
    </>}</Results>
  </section>
}

function Downloads({ id, editing }: { id: number; editing: boolean }) {
  const active = useRef<AbortController | null>(null)
  useEffect(() => () => active.current?.abort(), [])
  const file = useMutation({ mutationFn: (kind: 'template' | 'export') => {
    active.current = new AbortController()
    return download(id, kind, active.current.signal)
  } })
  return <>
    {editing && <Button compact variant="outline" disabled={file.isPending} onClick={() => file.mutate('template')}>Download template</Button>}
    <Button compact variant="outline" disabled={file.isPending} onClick={() => file.mutate('export')}>Export results</Button>
    <Failure error={file.error} />
  </>
}

function ResultDialog({ action, path, final, count, ready, close }: {
  action: Action; path: string; final: boolean; count: number; ready: boolean; close: (text: string) => void
}) {
  const [error, setError] = useState('')
  const mutation = useRoundMutation(async (form: FormData) => {
    if (action.kind === 'Publish results') {
      await api.put(path + '/publish')
      return 'Results published'
    }
    if (action.kind === 'Record result') {
      await api.put(path + '/results/' + action.id, { result: outcomes.parse(form.get('result')) })
      return 'Result saved'
    }
    const response = await api.post(path + '/results/import', form)
    const data = imported.parse(response.data)
    return data.processed + ' processed · ' + data.changed + ' changed'
  }, close)
  const errors = rowErrors.safeParse(axios.isAxiosError(mutation.error) && mutation.error.response?.data?.errors)
  return <Dialog title={action.kind} onDismiss={() => { if (!mutation.isPending) close('') }}>
    <form onSubmit={event => {
      event.preventDefault()
      const form = action.kind === 'Import CSV' ? new FormData() : new FormData(event.currentTarget)
      if (action.kind === 'Import CSV') {
        const input = event.currentTarget.elements.namedItem('file')
        const file = input instanceof HTMLInputElement && input.files?.[0]
        if (!(file instanceof File) || !file.size || file.size > 1048576) return setError('Choose a non-empty CSV up to 1 MiB.')
        form.set('file', file)
      }
      if (action.kind === 'Publish results' && !ready) return
      setError('')
      mutation.mutate(form)
    }}>
      <fieldset className="grid gap-4 text-sm" disabled={mutation.isPending}>
        {action.kind === 'Record result' ? <>
          <strong>{action.name} · #{action.id}</strong>
          <label>Result<Select name="result" required defaultValue={action.result ?? ''}>
            <option value="" disabled>Choose a result</option>
            {outcomes.options.map(value => <option key={value}>{value}</option>)}
          </Select></label>
        </> : action.kind === 'Import CSV' ? <>
          <p>Use the template with header <code>applicationId,result</code>. Enter PASSED, FAILED or ABSENT. Remove rows you want to leave unchanged.</p>
          <p>Up to 1,000 rows and 1 MiB per file. Valid uploads replace the listed results. One invalid row rejects the entire upload.</p>
          <Input name="file" aria-label="Results CSV" type="file" required accept=".csv,text/csv" />
        </> : <>
          <strong>Publish for all {count} candidates?</strong>
          <p>Passing candidates will be {final ? 'selected for this drive' : 'shortlisted for the next round'}.
            Failed and absent candidates will be rejected.</p>
          <p>This locks the results and queues email notifications. Publication cannot be undone.</p>
        </>}
        {error && <p role="alert">{error}</p>}
        <Failure error={mutation.error} />
        {errors.success && <ul className="max-h-40 overflow-auto text-destructive">
          {errors.data.map((item, index) => <li key={index}>Row {item.row} · {item.field} · {item.message}</li>)}
        </ul>}
        <Button type="submit" busy={mutation.isPending} disabled={action.kind === 'Publish results' && !ready}>
          {action.kind === 'Publish results' ? 'Confirm publication' : action.kind === 'Import CSV' ? 'Upload results' : 'Save result'}
        </Button>
      </fieldset>
    </form>
  </Dialog>
}
