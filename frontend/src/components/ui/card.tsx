import type { ComponentProps } from 'react'

export function Card({ className = '', ...props }: ComponentProps<'section'>) {
  return <section className={`min-w-0 rounded-2xl border bg-card shadow-[0_2px_5px_#14285005] ${className}`} {...props} />
}
