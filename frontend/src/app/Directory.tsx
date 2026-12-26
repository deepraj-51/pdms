import { useState } from 'react'
import { UsersRound } from 'lucide-react'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card } from '@/components/ui/card'
import { Dialog } from '@/components/ui/dialog'
import { Select } from '@/components/ui/field'
import { Table } from '@/components/ui/table'
import { Pagination } from '@/components/shared/Pagination'
import { EmptyState, ErrorState, LoadingState } from '@/components/shared/States'

const rows = [
  ['Ananya Rao', 'Computer Science', '9.20', 'Verified'],
  ['Kabir Shah', 'Electronics', '8.65', 'Pending'],
  ['Meera Nair', 'Information Technology', '8.90', 'Verified'],
  ['Dev Patel', 'Mechanical', '7.80', 'Pending'],
  ['Riya Bose', 'Electrical', '8.35', 'Verified'],
] as const
const colors = ['bg-indigo-100 text-indigo-800', 'bg-orange-100 text-orange-900', 'bg-teal-100 text-teal-900']
const size = 3

export function Directory() {
  const [page, setPage] = useState(0)
  const [state, setState] = useState('Ready')
  const [selected, select] = useState<typeof rows[number]>()
  return (
    <Card>
      <div className="flex flex-wrap items-center justify-between gap-3 border-b p-5">
        <h2 className="flex items-center gap-2 font-semibold"><UsersRound size={19} className="text-primary" />Student directory</h2>
        <label className="flex items-center gap-3 text-sm text-muted-foreground">
          Table state
          <span><Select value={state} onChange={e => setState(e.target.value)}>
            {['Ready', 'Loading', 'Empty', 'Error'].map(value => <option key={value}>{value}</option>)}
          </Select></span>
        </label>
      </div>
      {state === 'Loading' && <LoadingState label="Loading students" />}
      {state === 'Empty' && <EmptyState message="No students found" />}
      {state === 'Error' && <ErrorState message="Could not load students" onRetry={() => setState('Ready')} />}
      {state === 'Ready' && <>
        <Table caption="Sample students">
          <thead className="bg-muted text-xs text-muted-foreground">
            <tr>{['Student', 'Branch', 'CGPA', 'Status', 'Action'].map(label =>
              <th scope="col" key={label} className="last:text-right">{label}</th>)}</tr>
          </thead>
          <tbody>
            {rows.slice(page * size, (page + 1) * size).map((row, i) => {
              const [name, branch, cgpa, status] = row
              return (
                <tr key={name} className="hover:bg-muted/50">
                  <td className="font-medium"><div className="flex items-center gap-3">
                    <span aria-hidden className={`grid size-9 place-items-center rounded-full text-xs font-semibold ${colors[i]}`}>
                      {name.split(' ').map(word => word[0]).join('')}
                    </span>{name}
                  </div></td>
                  <td className="text-muted-foreground">{branch}</td>
                  <td className="tabular-nums">{cgpa}</td>
                  <td><Badge tone={status === 'Verified' ? 'success' : 'warning'}>{status}</Badge></td>
                  <td className="text-right"><Button compact variant="secondary" aria-label={`View ${name}`} onClick={() => select(row)}>View</Button></td>
                </tr>
              )
            })}
          </tbody>
        </Table>
        <Pagination page={page} size={size} totalElements={rows.length} onPageChange={setPage} />
      </>}
      {selected && <Dialog title={selected[0]} onDismiss={() => select(undefined)}>
        <p>{selected[1]} · CGPA {selected[2]}</p>
        <p className="mt-2 text-sm text-muted-foreground">Academic verification · {selected[3]}</p>
      </Dialog>}
    </Card>
  )
}
