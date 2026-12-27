import { useCallback, useState, type ReactNode } from 'react'
import { useQuery, useQueryClient, type UseQueryResult } from '@tanstack/react-query'
import axios from 'axios'
import { z } from 'zod'
import { RefreshCw, Search, SlidersHorizontal } from 'lucide-react'
import { api, errorMessage } from '@/api/client'
import { Button } from '@/components/ui/button'
import { Input, Select } from '@/components/ui/field'
import { Toast } from '@/components/ui/toast'
import { Table } from '@/components/ui/table'
import { EmptyState, ErrorState, LoadingState } from './States'
import { Pagination } from './Pagination'

export function pageOf<T>(row: z.ZodType<T>) {
  return z.object({ content: z.array(row), totalElements: z.number(), page: z.number(), size: z.number() })
}

type Filters = Record<string, string | number | boolean>

export function useDirectoryQuery<T>(path: string, schema: z.ZodType<T>, params: Filters = {}) {
  return useQuery({
    queryKey: ['directory', path, params],
    queryFn: async ({ signal }) => schema.parse((await api.get(path, { params, signal })).data),
    retry: false,
  })
}

export function useDirectory(sortBy: string) {
  const [params, setParams] = useState<Filters>({ page: 0, size: 10, sortBy, direction: 'asc' })
  const [message, setMessage] = useState('')
  const dismiss = useCallback(() => setMessage(''), [])
  const client = useQueryClient()
  function saved(text: string) {
    void client.invalidateQueries({ queryKey: ['directory'] })
    void client.invalidateQueries({ queryKey: ['admin-dashboard'] })
    setMessage(text)
  }
  return {
    params, setParams, saved, toast: <Toast message={message} onDismiss={dismiss} />,
    page: (page: number) => setParams(current => ({ ...current, page })),
  }
}

export function FilterBar({ placeholder, sort, apply, refresh, fetching, children, maxSearch = 120, onClear }: {
  placeholder: string; sort: Record<string, string>; apply: (params: Filters) => void
  refresh: () => void; fetching: boolean; children?: ReactNode; maxSearch?: number; onClear?: () => void
}) {
  return (
    <form className="directory-filters flex flex-wrap items-center gap-2.5 border-b p-4 [&_select]:w-auto [&_select]:max-w-full"
      onSubmit={event => {
        event.preventDefault()
        const next: Filters = { page: 0 }
        new FormData(event.currentTarget).forEach((v, key) => {
          if (typeof v === 'string' && v.trim()) next[key] = v.trim()
        })
        apply(next)
      }}
      onReset={() => {
        apply({ page: 0, size: 10, sortBy: Object.keys(sort)[0]!, direction: 'asc' })
        onClear?.()
      }}>
      <div className="relative min-w-44 flex-1 [&_input]:pl-9">
        <Search className="absolute left-3 top-3 text-muted-foreground" size={16} />
        <Input name="search" type="search" maxLength={maxSearch} placeholder={placeholder} aria-label={placeholder} />
      </div>
      {children}
      <Select name="sortBy" aria-label="Sort by">
        {Object.entries(sort).map(([key, title]) => <option key={key} value={key}>Sort by {title}</option>)}
      </Select>
      <Select name="direction" aria-label="Direction">
        <option value="asc">Ascending</option><option value="desc">Descending</option>
      </Select>
      <Select name="size" aria-label="Rows per page">
        {[10, 20, 50, 100].map(size => <option key={size} value={size}>{size} rows</option>)}
      </Select>
      <Button type="submit">Apply</Button>
      <Button type="reset" variant="ghost">Reset</Button>
      <Button aria-label="Refresh list" title="Refresh list" variant="outline" disabled={fetching} onClick={refresh}>
        <RefreshCw size={16} className={fetching ? 'motion-safe:animate-spin' : ''} />
      </Button>
    </form>
  )
}

export function Results<T>({ query, children }: { query: UseQueryResult<T>; children: (data: T) => ReactNode }) {
  if (query.isPending) return <LoadingState label="Loading records" />
  if (query.isError) return <ErrorState message={failure(query.error)} onRetry={() => void query.refetch()} />
  return children(query.data)
}

export function DirectoryTable<T>({ caption, columns, result, page, row }: {
  caption: string; columns: string[]
  result: { content: T[]; page: number; size: number; totalElements: number }
  page: (index: number) => void; row: (item: T) => ReactNode
}) {
  const [hidden, setHidden] = useState<string[]>([])
  const [compact, setCompact] = useState(false)
  if (!result.content.length) return result.page === 0
    ? <EmptyState message={`No matching ${caption.toLowerCase()}`} />
    : <div className="p-6"><Button onClick={() => page(0)}>Return to first page</Button></div>
  return <>
    <details className="border-b px-4 py-2 text-xs text-muted-foreground">
      <summary className="flex w-fit cursor-pointer items-center gap-2 rounded-md py-1 font-medium hover:text-primary">
        <SlidersHorizontal size={14} />Table view{hidden.length > 0 && ' · ' + hidden.length + ' hidden'}
      </summary>
      <div className="flex flex-wrap items-center gap-4 py-2">
        <label className="flex items-center gap-2"><input type="checkbox" checked={compact}
          onChange={event => setCompact(event.target.checked)} />Compact rows</label>
        <fieldset className="flex flex-wrap gap-3">
          <legend className="sr-only">Visible columns</legend>
          {columns.slice(1, -1).map(name => <label key={name} className="flex items-center gap-1.5">
            <input type="checkbox" checked={!hidden.includes(name)}
              onChange={event => setHidden(event.target.checked ? hidden.filter(v => v !== name) : [...hidden, name])} />Show {name}
          </label>)}
        </fieldset>
        <Button compact variant="ghost" onClick={() => { setHidden([]); setCompact(false) }}>Restore defaults</Button>
      </div>
    </details>
    <Table caption={caption} data-density={compact ? 'compact' : 'comfortable'}
      data-hidden={hidden.map(name => columns.indexOf(name) + 1).join(' ')}>
      <thead className="bg-muted text-xs text-muted-foreground">
        <tr>{columns.map(c => <th key={c} scope="col" className="last:text-right">{c}</th>)}</tr>
      </thead>
      <tbody>{result.content.map(row)}</tbody>
    </Table>
    <Pagination {...result} onPageChange={page} />
  </>
}

export function failure(error: unknown) {
  if (axios.isAxiosError(error) && error.config?.url?.startsWith('/auth/invitations/') &&
      (!error.response || error.response.status >= 500)) {
    return 'Invitation delivery could not be confirmed. Check email configuration before sending a new code.'
  }
  if (axios.isAxiosError(error) && [400, 404, 409, 413, 422].includes(error.response?.status ?? 0)) {
    const body = error.response?.data
    if (body?.errors && typeof body.errors === 'object') {
      const fields = Object.values(body.errors).filter(value => typeof value === 'string')
      if (fields.length) return fields.join(' ')
    }
    if (typeof body?.detail === 'string') return body.detail
    if (error.response?.status === 413) return 'Upload exceeds the server limit.'
  }
  return errorMessage(error, 'Unable to complete this request. Refresh to check the latest records.')
}

export function Failure({ error }: { error: unknown }) {
  return error ? <p role="alert" className="break-words rounded-lg bg-rose-50 p-3 text-sm text-destructive">{failure(error)}</p> : null
}

export function Heading({ title, description, children }: { title: string; description: string; children: ReactNode }) {
  return <div className="mb-6 flex flex-wrap items-center justify-between gap-4">
    <div><h1 className="text-3xl font-bold tracking-tight">{title}</h1>
      <p className="mt-1 text-sm text-muted-foreground">{description}</p></div>
    <div className="flex flex-wrap gap-2">{children}</div>
  </div>
}
