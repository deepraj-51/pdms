import type { ComponentProps } from 'react'
import { LoaderCircle } from 'lucide-react'
import { cva } from 'class-variance-authority'
import { cn } from '@/utils/cn'

const variants = {
  primary: 'bg-primary text-primary-foreground shadow-sm hover:bg-primary/90',
  secondary: 'bg-secondary text-secondary-foreground hover:bg-indigo-100',
  outline: 'border border-input bg-card hover:bg-muted',
  ghost: 'hover:bg-muted text-muted-foreground',
  destructive: 'bg-[#be2340] text-white hover:bg-[#a41c38]',
}

const buttonStyles = cva(
  'inline-flex items-center justify-center gap-2 rounded-lg font-semibold transition-colors disabled:opacity-50',
  { variants: { variant: variants, compact: { true: 'min-h-8 px-2.5 text-xs', false: 'min-h-10 px-4 text-sm' } } },
)

type ButtonProps = ComponentProps<'button'> & {
  variant?: keyof typeof variants
  busy?: boolean
  compact?: boolean
}

export function Button({ variant = 'primary', busy, compact, disabled, children,
  type = 'button', className, ...props }: ButtonProps) {
  return (
    <button type={type} disabled={disabled || busy} aria-busy={busy}
      className={cn(buttonStyles({ variant, compact: !!compact }), className)}
      {...props}>
      {busy && <LoaderCircle size={16} className="motion-safe:animate-spin" />}
      {children}
    </button>
  )
}
