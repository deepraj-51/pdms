import { useCallback, useState } from 'react'
import { Bell, Blocks, GraduationCap, MousePointer2, Palette, RotateCcw, TextCursorInput, Trash2 } from 'lucide-react'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card } from '@/components/ui/card'
import { ConfirmDialog } from '@/components/ui/dialog'
import { Field, Input, Select } from '@/components/ui/field'
import { Toast } from '@/components/ui/toast'
import { cn } from '@/utils/cn'
import { Directory } from './Directory'
import { Foundations } from './Foundations'

export function App() {
  const [revision, reset] = useState(0)
  const [components, showComponents] = useState(true)
  return (
    <>
    <header className="border-b bg-card">
      <div className="mx-auto flex max-w-6xl items-center gap-3 px-5 py-4 sm:px-8">
        <span className="rounded-xl bg-primary p-2 text-white"><GraduationCap size={24} /></span>
        <strong className="text-xl tracking-tight" title="Placement Drive Management System">PDMS</strong>
        <span className="hidden border-l pl-4 text-sm font-medium text-muted-foreground sm:inline">Design system</span>
        <span className="ml-auto"><Badge tone="info">Local preview</Badge></span>
      </div>
    </header>
    <main className="mx-auto max-w-6xl px-5 py-9 sm:px-8">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-3xl font-bold tracking-tight">Component library</h1>
          <p className="mt-2 text-sm text-muted-foreground">Try the placement portal controls with sample data. Changes stay on this page.</p>
        </div>
        <Button variant="outline" onClick={() => { reset(n => n + 1); showComponents(true) }}>
          <RotateCcw size={16} />Reset preview
        </Button>
      </div>
      <div className="my-6 flex gap-6 border-b">
        {['Components', 'Foundations'].map((label, i) =>
          <button key={label} aria-pressed={components === (i === 0)} onClick={() => showComponents(i === 0)}
            className={cn('flex items-center gap-2 border-b-2 py-3 text-sm font-semibold',
              components === (i === 0) ? 'border-primary text-primary' : 'border-transparent text-muted-foreground')}>
            {i === 0 ? <Blocks size={17} /> : <Palette size={17} />}{label}
          </button>)}
      </div>
      <div hidden={!components}><Preview key={revision} /></div>
      {!components && <Foundations />}
    </main>
    </>
  )
}

function Preview() {
  const [name, setName] = useState('')
  const [error, setError] = useState('')
  const [confirm, setConfirm] = useState(false)
  const [toast, notify] = useState('')
  const dismiss = useCallback(() => notify(''), [])
  const heading = 'mb-5 flex items-center gap-2 font-semibold [&_svg]:text-primary'
  return (
    <div className="space-y-5">
      <div className="grid gap-5 lg:grid-cols-3">
        <Card className="p-5">
          <h2 className={heading}><MousePointer2 size={18} />Buttons</h2>
          <div className="grid grid-cols-2 gap-3">
            <Button onClick={() => notify('Primary action selected')}>Primary</Button>
            <Button variant="secondary" onClick={() => notify('Secondary action selected')}>Secondary</Button>
            <Button variant="outline" onClick={() => notify('Outline action selected')}>Outline</Button>
            <Button variant="destructive" onClick={() => setConfirm(true)}><Trash2 size={15} />Delete</Button>
            <Button busy>Saving</Button>
            <Button disabled variant="outline">Disabled</Button>
          </div>
        </Card>
        <Card className="p-5">
          <h2 className={heading}><TextCursorInput size={18} />Form controls</h2>
          <form className="grid gap-3" onSubmit={event => {
            event.preventDefault()
            if (!name.trim()) return setError('Enter a student name')
            notify('Sample form validated')
          }}>
            <Field label="Student name" error={error}>{props =>
              <Input {...props} value={name} placeholder="Enter full name"
                onChange={e => { setName(e.target.value); setError('') }} />}
            </Field>
            <div className="flex items-end gap-3">
              <div className="flex-1">
                <Field label="Branch">{props =>
                  <Select {...props}><option>CSE</option><option>ECE</option><option>IT</option></Select>}
                </Field>
              </div>
              <Button type="submit">Validate</Button>
            </div>
          </form>
        </Card>
        <Card className="p-5">
          <h2 className={heading}><Bell size={18} />Status & feedback</h2>
          <div className="flex flex-wrap gap-2">
            <Badge tone="success">Verified</Badge><Badge tone="warning">Pending</Badge>
            <Badge tone="danger">Rejected</Badge><Badge tone="info">Open</Badge><Badge tone="neutral">Draft</Badge>
          </div>
          <div className="mt-5 border-t pt-4">
            <Button variant="outline" className="w-full" onClick={() => notify('Sample notification sent')}>
              <Bell size={16} />Show notification
            </Button>
          </div>
        </Card>
      </div>
      <Directory />
      {confirm && <ConfirmDialog title="Delete sample input?" confirmLabel="Delete input" onDismiss={() => setConfirm(false)}
        onConfirm={() => { setName(''); setError(''); setConfirm(false); notify('Sample input cleared') }}>
        This clears the student name in the preview form. Directory records will stay unchanged.
      </ConfirmDialog>}
      <Toast message={toast} onDismiss={dismiss} />
    </div>
  )
}
