import { useState } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { RefreshCw } from 'lucide-react'
import { Failure, Heading, useDirectoryQuery } from '@/components/shared/directory'
import { Button } from '@/components/ui/button'
import { Select } from '@/components/ui/field'
import type { Scope } from '@/features/dashboard/data'
import { branchRows, root, trends } from './data'
import { Branches, Companies, Drives, StudentList } from './Tables'
import { Compensation, Funnel, Monthly, Trends } from './Analytics'

const sections = { Branches, 'Batch trends': Trends, Monthly, Companies, Drives, Funnel, Packages: Compensation, Students: StudentList }

export default function Reports() {
  const [scope, setScope] = useState<Scope>({})
  const [section, setSection] = useState<keyof typeof sections>('Branches')
  const client = useQueryClient()
  // Unfiltered choices remain available when a batch and branch have no students in common.
  const years = useDirectoryQuery(root + 'trends', trends)
  const branches = useDirectoryQuery(root + 'branches', branchRows)
  const Report = sections[section]
  const [refreshing, setRefreshing] = useState(false)
  async function refresh() {
    setRefreshing(true)
    try {
      await client.invalidateQueries({ predicate: query =>
        query.queryKey[0] === 'directory' && String(query.queryKey[1]).startsWith('/reports/'),
      })
    } finally {
      setRefreshing(false)
    }
  }
  return <>
    <Heading title="Reports" description="Compare placement outcomes by batch and branch.">
      <Button variant="outline" busy={refreshing} onClick={() => void refresh()}><RefreshCw size={16} />Refresh reports</Button>
    </Heading>
    <div className="mb-4 flex flex-wrap items-end gap-3 rounded-xl border bg-card p-4 text-sm">
      <label className="grid gap-1">Batch year
        <Select value={scope.batchYear ?? ''} onChange={event => {
          const next = { ...scope }
          if (event.target.value) next.batchYear = Number(event.target.value)
          else delete next.batchYear
          setScope(next)
        }}>
          <option value="">All batches</option>
          {years.data?.map(row => <option key={row.batchYear}>{row.batchYear}</option>)}
        </Select>
      </label>
      <label className="grid min-w-0 max-w-full gap-1 sm:w-72">Branch
        <Select value={scope.branchCode ?? ''} onChange={event => {
          const next = { ...scope }
          if (event.target.value) next.branchCode = event.target.value
          else delete next.branchCode
          setScope(next)
        }}>
          <option value="">All branches</option>
          {branches.data?.map(row => <option key={row.branchCode} value={row.branchCode}>{row.branchCode} · {row.branchName}</option>)}
        </Select>
      </label>
      <Button variant="ghost" onClick={() => setScope({})}>Clear filters</Button>
      <Failure error={years.error || branches.error} />
    </div>
    <div role="group" aria-label="Report type" className="mb-5 flex flex-wrap gap-1 rounded-xl bg-muted p-1">
      {Object.keys(sections).map(key => <Button compact key={key} aria-pressed={section === key}
        variant={section === key ? 'primary' : 'ghost'} onClick={() => setSection(key as keyof typeof sections)}>{key}</Button>)}
    </div>
    <Report scope={scope} />
  </>
}
