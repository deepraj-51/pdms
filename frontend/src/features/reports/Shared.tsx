import type { ReactNode } from 'react'
import { Table } from '@/components/ui/table'
import { EmptyState } from '@/components/shared/States'
import { number, type Scope } from '@/features/dashboard/data'
import { Export } from '@/features/applications/Export'
import { root } from './data'

export type Props = { scope: Scope }
export const rate = (value: number) => number(value) + '%'
export const ctc = (value: number | null | undefined) => value == null ? '—' : number(value) + ' LPA'
export const definition = 'A placement requires an accepted offer with CTC. Each student counts once at their highest accepted CTC.'

export function ReportCard({ title, note, children, csv, scope }: Props & {
  title: string; note: string; children: ReactNode; csv?: 'branches' | 'companies' | 'drives' | 'packages'
}) {
  return <section className="min-w-0 overflow-hidden rounded-2xl border bg-card">
    <div className="p-5">
      <h2 className="text-lg font-semibold">{title}</h2>
      <p className="mt-1 text-sm text-muted-foreground">{note}</p>
    </div>
    {children}
    {csv && <div className="border-t p-4">
      <Export key={JSON.stringify(scope)} params={scope} path={root + csv} filename={csv + '.csv'}
        note={csv === 'packages' ? 'The download contains the CTC distribution.' : undefined} />
    </div>}
  </section>
}

export function Grid({ title, columns, rows }: { title: string; columns: string[]; rows: ReactNode[][] }) {
  if (!rows.length) return <EmptyState message="No matching records" />
  return <Table caption={title}>
    <thead className="bg-muted text-xs text-muted-foreground">
      <tr>{columns.map(label => <th key={label} scope="col" className="text-right first:text-left">{label}</th>)}</tr>
    </thead>
    <tbody>{rows.map((cells, index) => <tr key={index} className="tabular-nums hover:bg-muted/40">
      {cells.map((cell, i) => <td key={columns[i]} className="text-right first:text-left first:font-medium">{cell}</td>)}
    </tr>)}</tbody>
  </Table>
}

export function Metrics({ fields }: { fields: Record<string, string | number> }) {
  return <dl className="grid grid-cols-2 gap-3 p-5 pt-0 xl:grid-cols-4">
    {Object.entries(fields).map(([label, value]) => <div key={label} className="min-w-0 rounded-xl bg-muted p-3">
      <dt className="text-xs text-muted-foreground">{label}</dt>
      <dd className="mt-2 break-words text-lg font-semibold tabular-nums">{value}</dd>
    </div>)}
  </dl>
}

export function Bars({ values, percent = false }: { values: [string, number][]; percent?: boolean }) {
  const max = percent ? 100 : Math.max(1, ...values.map(([, value]) => value))
  return <ul className="mx-5 mb-5 max-h-80 space-y-3 overflow-auto">
    {values.map(([label, value]) => <li key={label} className="flex items-center gap-3 text-sm">
      <span className="w-24">{label}</span>
      <div aria-hidden className="h-3 flex-1 overflow-hidden rounded bg-muted">
        <div className="h-full rounded bg-primary" style={{ width: value / max * 100 + '%' }} />
      </div>
      <strong className="min-w-14 text-right tabular-nums">{percent ? rate(value) : number(value)}</strong>
    </li>)}
  </ul>
}
