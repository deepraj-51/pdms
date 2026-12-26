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
    <div role="status" className="grid justify-items-center gap-3 p-12 text-muted-foreground">
      <Inbox size={32} />{message}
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
