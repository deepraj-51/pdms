import { ChevronLeft, ChevronRight } from 'lucide-react'
import { Button } from '@/components/ui/button'

type Props = {
  page: number
  size: number
  totalElements: number
  onPageChange: (page: number) => void
}

export function Pagination({ page, size, totalElements, onPageChange }: Props) {
  const end = Math.min(totalElements, (page + 1) * size)
  return (
    <nav aria-label="Pagination" className="flex flex-wrap items-center justify-between gap-3 p-4 text-sm text-muted-foreground">
      <span aria-live="polite">{totalElements ? page * size + 1 : 0}–{end} of {totalElements}</span>
      <div className="flex items-center gap-2">
        <Button compact variant="outline" aria-label="Previous page" disabled={page <= 0}
          onClick={() => onPageChange(page - 1)}><ChevronLeft size={16} /></Button>
        <span className="px-1">Page {page + 1}</span>
        <Button compact variant="outline" aria-label="Next page" disabled={end >= totalElements}
          onClick={() => onPageChange(page + 1)}><ChevronRight size={16} /></Button>
      </div>
    </nav>
  )
}
