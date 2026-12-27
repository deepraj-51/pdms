import { CircleAlert, Inbox } from 'lucide-react'
import { Button } from '@/components/ui/button'

export function LoadingState({ label }: { label: string }) {
  return (
    <div role="status" className="grid gap-5 p-6">
      <span className="sr-only">{label}</span>
      {[1, 2, 3].map(row => <div key={row} className="h-10 rounded-lg bg-slate-100 motion-safe:animate-pulse" />)}
    </div>
  )
}

export function EmptyState({ message }: { message: string }) {
  return (
    <div role="status" className="grid justify-items-center gap-5 px-5 py-12 text-center text-sm font-medium text-muted-foreground">
      <span aria-hidden className="relative rounded-2xl bg-secondary p-4 text-secondary-foreground ring-8 ring-secondary/40">
        <Inbox size={28} strokeWidth={1.6} />
        <span className="absolute top-2 right-2 size-2 rounded-full bg-teal-500" />
      </span>
      {message}
    </div>
  )
}

export function ErrorState({ message, onRetry }: { message: string; onRetry: () => void }) {
  return (
    <div role="alert" className="grid justify-items-center gap-3 p-8">
      <CircleAlert className="text-destructive" />{message}
      <Button variant="outline" onClick={onRetry}>Retry</Button>
    </div>
  )
}
