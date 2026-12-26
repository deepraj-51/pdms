import { useState } from 'react'
import { Pie, PieChart } from 'recharts'
import { Card } from '@/components/ui/card'
import { EmptyState } from '@/components/shared/States'
import { cn } from '@/utils/cn'
import { number, type Branch, type Summary } from './data'

export function BranchChart({ rows }: { rows: Branch[] }) {
  const [rate, setRate] = useState(false)
  const max = Math.max(1, ...rows.map(row => row.students))
  return (
    <Card className="p-5 sm:p-6">
      <div className="mb-5 flex flex-wrap items-center justify-between gap-3">
        <h2 className="text-lg font-semibold tracking-tight">Placements by branch</h2>
        <div className="flex rounded-lg bg-muted p-1 text-xs font-semibold">
          {['Students', 'Rate'].map((label, i) =>
            <button key={label} type="button" aria-pressed={rate === !!i} onClick={() => setRate(!!i)}
              className={cn('rounded-md px-3 py-1.5 text-muted-foreground', rate === !!i && 'bg-card text-primary shadow-sm')}>
              {label}
            </button>)}
        </div>
      </div>
      <div className="mb-5 flex flex-wrap gap-5 text-xs text-muted-foreground">
        <span><i className="mr-2 inline-block size-2.5 rounded-sm bg-primary" />Placed</span>
        <span><i className="mr-2 inline-block size-2.5 rounded-sm bg-indigo-200" />Unplaced</span>
      </div>
      {!rows.length ? <EmptyState message="No students in this group" /> :
        <ul className="max-h-64 space-y-4 overflow-auto pr-1">
          {rows.map(row => {
            const scale = rate ? row.students || 1 : max
            const detail = row.branchName + ' · ' + row.placed + ' placed · ' + row.unplaced + ' unplaced'
            return (
              <li key={row.branchCode} title={detail} className="flex items-center gap-3 text-sm">
                <span className="w-16 shrink-0 break-words font-medium">{row.branchCode}</span>
                <span className="sr-only">{detail}</span>
                <div aria-hidden className="flex h-5 flex-1 overflow-hidden rounded-md bg-muted">
                  <div className="bg-primary" style={{ width: row.placed / scale * 100 + '%' }} />
                  <div className="bg-indigo-200" style={{ width: row.unplaced / scale * 100 + '%' }} />
                </div>
                <span className="min-w-16 text-right text-xs font-semibold tabular-nums">
                  {rate ? number(row.placementPercentage) + '%' : number(row.placed) + ' / ' + number(row.students)}
                </span>
              </li>
            )
          })}
        </ul>}
      <p className="mt-5 text-xs text-muted-foreground">{rate ? 'Share of students placed in each branch' : 'Placed students / total students'}</p>
    </Card>
  )
}

export function OfferChart({ offers }: { offers: Summary['offers'] }) {
  const [active, setActive] = useState<string>()
  const items = [
    { name: 'Accepted', value: offers.accepted, fill: '#0d9488' },
    { name: 'Pending', value: offers.pending, fill: '#e69b24' },
    { name: 'Declined', value: offers.declined, fill: '#e35a73' },
    { name: 'Expired', value: offers.expired, fill: '#94a3b8' },
  ]
  const selected = items.find(item => item.name === active)
  return (
    <Card className="p-5 sm:p-6">
      <h2 className="text-lg font-semibold tracking-tight">Offer status</h2>
      {!offers.total ? <EmptyState message="No offers issued" /> :
        <div className="mt-5 flex flex-wrap items-center justify-evenly gap-4">
          <div className="relative" aria-hidden onMouseLeave={() => setActive(undefined)}>
            <PieChart width={172} height={172} accessibilityLayer={false}>
              <Pie data={items} dataKey="value" innerRadius={59} outerRadius={83}
                startAngle={90} endAngle={-270} strokeWidth={2} isAnimationActive={false}
                onMouseEnter={(_, index) => setActive(items[index]?.name)} />
            </PieChart>
            <div className="pointer-events-none absolute inset-0 grid place-content-center text-center">
              <strong className="text-2xl">{number(selected?.value ?? offers.total)}</strong>
              <span className="text-xs text-muted-foreground">{selected?.name ?? 'Total offers'}</span>
            </div>
          </div>
          <div className="min-w-32 flex-1 space-y-1">
            {items.map(item =>
              <button type="button" key={item.name} aria-pressed={item.name === active}
                className="flex w-full items-center gap-2 rounded-lg px-2 py-2 text-sm hover:bg-muted aria-pressed:bg-muted"
                onClick={() => setActive(item.name === active ? undefined : item.name)}>
                <i className="size-2.5 rounded-full" style={{ background: item.fill }} />
                {item.name}<strong className="ml-auto">{number(item.value)}</strong>
              </button>)}
          </div>
        </div>}
    </Card>
  )
}
