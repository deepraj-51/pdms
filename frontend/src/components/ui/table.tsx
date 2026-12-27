import { useEffect, useRef, useState, type ComponentProps } from 'react'
import { ArrowLeft, ArrowRight } from 'lucide-react'

export function Table({ caption, children, ...props }: ComponentProps<'table'> & { caption: string }) {
  const region = useRef<HTMLDivElement>(null)
  const [edges, setEdges] = useState({ left: false, right: false })
  useEffect(() => {
    const el = region.current!
    function measure() {
      const left = el.scrollLeft > 1
      const right = el.scrollLeft + el.clientWidth < el.scrollWidth - 1
      setEdges(old => old.left === left && old.right === right ? old : { left, right })
    }
    measure()
    const observer = typeof ResizeObserver === 'undefined' ? null : new ResizeObserver(measure)
    observer?.observe(el)
    observer?.observe(el.querySelector('table')!)
    el.addEventListener('scroll', measure)
    return () => {
      observer?.disconnect()
      el.removeEventListener('scroll', measure)
    }
  }, [])
  function scroll(direction: number) {
    const el = region.current!
    el.scrollBy({ left: direction * el.clientWidth * 0.8 })
  }
  return (
    <>
    {(edges.left || edges.right) && <div className="flex items-center justify-end gap-1 border-b px-3 py-1 text-xs text-muted-foreground">
      <span className="mr-auto">More columns</span>
      <button type="button" aria-label={'Scroll ' + caption + ' left'} disabled={!edges.left} onClick={() => scroll(-1)}
        className="rounded-lg p-2 text-primary hover:bg-muted disabled:opacity-30"><ArrowLeft size={18} /></button>
      <button type="button" aria-label={'Scroll ' + caption + ' right'} disabled={!edges.right} onClick={() => scroll(1)}
        className="rounded-lg p-2 text-primary hover:bg-muted disabled:opacity-30"><ArrowRight size={18} /></button>
    </div>}
    <div ref={region} className="max-h-[68dvh] overflow-auto [scroll-padding-top:3rem] [&_thead]:sticky [&_thead]:top-0 [&_thead]:z-10 [&_thead]:bg-muted" role="region" aria-label={caption} tabIndex={0}>
      <table className="w-full text-left text-sm whitespace-nowrap [&_td]:px-4 [&_td]:py-3 [&_th]:px-4 [&_th]:py-3 [&_th]:font-medium [&_tr]:border-b [&_tbody_tr:hover]:bg-muted [&_tbody_tr:focus-within]:bg-secondary" {...props}>
        <caption className="sr-only">{caption}</caption>
        {children}
      </table>
    </div>
    </>
  )
}
