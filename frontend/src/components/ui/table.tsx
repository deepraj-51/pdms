import type { ComponentProps } from 'react'

export function Table({ caption, children, ...props }: ComponentProps<'table'> & { caption: string }) {
  return (
    <div className="overflow-x-auto" role="region" aria-label={caption} tabIndex={0}>
      <table className="w-full text-left text-sm whitespace-nowrap [&_td]:px-5 [&_td]:py-3 [&_th]:px-5 [&_th]:py-3 [&_th]:font-medium [&_tr]:border-b" {...props}>
        <caption className="sr-only">{caption}</caption>
        {children}
      </table>
    </div>
  )
}
