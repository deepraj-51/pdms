import { useEffect, useState } from 'react'
import { CheckCircle2, X } from 'lucide-react'

export function Toast({ message, onDismiss }: {
  message: string
  onDismiss: () => void
}) {
  return <div role="status" aria-live="polite" className="fixed bottom-5 right-5 z-50 max-w-[calc(100%-2.5rem)]">
    {message && <Notice key={message} message={message} onDismiss={onDismiss} />}
  </div>
}

function Notice({ message, onDismiss }: { message: string; onDismiss: () => void }) {
  const [hover, setHover] = useState(false)
  const [focus, setFocus] = useState(false)
  useEffect(() => {
    if (!message || hover || focus) return
    const timer = window.setTimeout(onDismiss, 5000)
    return () => window.clearTimeout(timer)
  }, [message, onDismiss, hover, focus])

  return (
        <div onMouseEnter={() => setHover(true)} onMouseLeave={() => setHover(false)}
          onFocus={() => setFocus(true)} onBlur={() => setFocus(false)}
          className="flex items-center gap-3 rounded-xl border bg-card p-4 text-sm font-medium shadow-lg">
          <CheckCircle2 className="size-5 shrink-0 text-emerald-700" />
          {message}
          <button aria-label="Dismiss notification" className="rounded p-1 hover:bg-muted" onClick={onDismiss}>
            <X size={16} />
          </button>
        </div>
  )
}
