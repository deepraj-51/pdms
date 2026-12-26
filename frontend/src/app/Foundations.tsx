import { Card } from '@/components/ui/card'

const palette = [
  ['Primary', 'bg-primary'], ['Secondary', 'bg-secondary'], ['Destructive', 'bg-destructive'],
  ['Foreground', 'bg-foreground'], ['Muted', 'bg-muted'], ['Background', 'bg-background'],
]

export function Foundations() {
  return (
    <div className="grid gap-5 md:grid-cols-2">
      <Card className="p-6">
        <h2 className="mb-5 font-semibold">Color palette</h2>
        <div className="grid grid-cols-2 gap-4 sm:grid-cols-3">
          {palette.map(([label, color]) => <div key={label} className="text-sm">
            <div className={`mb-2 h-20 rounded-lg border ${color}`} />{label}
          </div>)}
        </div>
      </Card>
      <Card className="space-y-5 p-6">
        <h2 className="font-semibold">Typography</h2>
        <p className="text-3xl font-bold tracking-tight">Page title</p>
        <p className="text-xl font-semibold">Section heading</p>
        <p>Body text for descriptions and instructions.</p>
        <p className="text-sm text-muted-foreground">Supporting text for forms and tables.</p>
        <p className="text-xs font-semibold uppercase tracking-widest">Small label</p>
      </Card>
    </div>
  )
}
