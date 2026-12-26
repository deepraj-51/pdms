import { useCallback, useState, type ReactNode } from 'react'
import { useQuery, useQueryClient, type UseQueryResult } from '@tanstack/react-query'
import axios from 'axios'
import { z } from 'zod'
import { RefreshCw, Search } from 'lucide-react'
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
    <form className="flex flex-wrap items-center gap-3 border-b p-4 [&_select]:w-auto [&_select]:max-w-full"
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
  if (!result.content.length) return result.page === 0
    ? <EmptyState message={`No matching ${caption.toLowerCase()}`} />
    : <div className="p-6"><Button onClick={() => page(0)}>Return to first page</Button></div>
  return <>
    <Table caption={caption}>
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
