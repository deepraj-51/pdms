import { ChevronLeft, ChevronRight, ChevronsLeft, ChevronsRight } from 'lucide-react'
import { Button } from '@/components/ui/button'

type Props = {
  page: number
  size: number
  totalElements: number
  onPageChange: (page: number) => void
}

export function Pagination({ page, size, totalElements, onPageChange }: Props) {
  const end = Math.min(totalElements, (page + 1) * size)
  const pages = Math.max(1, Math.ceil(totalElements / size))
  return (
    <nav aria-label="Pagination" className="flex flex-wrap items-center justify-between gap-3 p-4 text-sm text-muted-foreground">
      <span aria-live="polite" aria-atomic="true">{end > page * size ? page * size + 1 : 0}–{end > page * size ? end : 0} of {totalElements}</span>
      <div className="flex flex-wrap items-center gap-1">
        {pages > 2 && <Button compact variant="outline" aria-label="First page" disabled={page <= 0}
          onClick={() => onPageChange(0)}><ChevronsLeft size={16} /></Button>}
        <Button compact variant="outline" aria-label="Previous page" disabled={page <= 0}
          onClick={() => onPageChange(page - 1)}><ChevronLeft size={16} /></Button>
        <span className="px-1 tabular-nums">Page {page + 1} of {pages}</span>
        <Button compact variant="outline" aria-label="Next page" disabled={end >= totalElements}
          onClick={() => onPageChange(page + 1)}><ChevronRight size={16} /></Button>
        {pages > 2 && <Button compact variant="outline" aria-label="Last page" disabled={page >= pages - 1}
          onClick={() => onPageChange(pages - 1)}><ChevronsRight size={16} /></Button>}
      </div>
    </nav>
  )
}
