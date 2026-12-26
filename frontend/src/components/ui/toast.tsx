import { useEffect } from 'react'
import { CheckCircle2, X } from 'lucide-react'

export function Toast({ message, onDismiss }: {
  message: string
  onDismiss: () => void
}) {
  useEffect(() => {
    if (!message) return
    const timer = window.setTimeout(onDismiss, 5000)
    return () => window.clearTimeout(timer)
  }, [message, onDismiss])

  return (
    <div role="status" aria-live="polite" className="fixed bottom-5 right-5 z-50 max-w-[calc(100%-2.5rem)]">
      {message && (
        <div className="flex items-center gap-3 rounded-xl border bg-card p-4 text-sm font-medium shadow-lg">
          <CheckCircle2 className="size-5 shrink-0 text-emerald-700" />
          {message}
          <button aria-label="Dismiss notification" className="rounded p-1 hover:bg-muted" onClick={onDismiss}>
            <X size={16} />
          </button>
        </div>
      )}
    </div>
  )
}
