import { useRef, type ReactNode } from 'react'
import * as Modal from '@radix-ui/react-dialog'
import { X } from 'lucide-react'
import { Button } from './button'

type DialogProps = {
  title: string
  children: ReactNode
  onDismiss: () => void
}

export function Dialog({ title, children, onDismiss }: DialogProps) {
  const opener = useRef<HTMLElement | null>(null)

  return (
    <Modal.Root open onOpenChange={open => { if (!open) onDismiss() }}>
      <Modal.Portal>
        <Modal.Overlay className="fixed inset-0 z-40 bg-slate-950/40" />
        <Modal.Content aria-describedby={undefined}
          onOpenAutoFocus={() => {
            if (document.activeElement instanceof HTMLElement) opener.current = document.activeElement
          }}
          onCloseAutoFocus={event => {
            event.preventDefault()
            opener.current?.focus()
          }}
          className="fixed left-1/2 top-1/2 z-50 max-h-[90dvh] w-[min(28rem,90vw)] -translate-x-1/2 -translate-y-1/2 overflow-auto rounded-2xl bg-card p-6 shadow-xl">
          <div className="mb-4 flex items-center justify-between gap-3">
            <Modal.Title className="text-lg font-semibold">{title}</Modal.Title>
            <Modal.Close asChild>
              <Button compact variant="ghost" aria-label="Close dialog"><X size={18} /></Button>
            </Modal.Close>
          </div>
          {children}
        </Modal.Content>
      </Modal.Portal>
    </Modal.Root>
  )
}

export function ConfirmDialog({ title, children, onDismiss, onConfirm, confirmLabel }: DialogProps & {
  onConfirm: () => void
  confirmLabel: string
}) {
  return (
    <Dialog title={title} onDismiss={onDismiss}>
      <div className="text-sm text-muted-foreground">{children}</div>
      <div className="mt-6 flex justify-end gap-2">
        <Button variant="outline" onClick={onDismiss}>Cancel</Button>
        <Button variant="destructive" onClick={onConfirm}>{confirmLabel}</Button>
      </div>
    </Dialog>
  )
}
