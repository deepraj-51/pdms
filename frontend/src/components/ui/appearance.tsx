import { useEffect, useState } from 'react'
import { Monitor, Moon, Sun } from 'lucide-react'

type Mode = 'system' | 'light' | 'dark'
const key = 'placeflow.theme'

function preference(): Mode {
  try {
    const value = localStorage.getItem(key)
    if (value === 'dark' || value === 'light') return value
  } catch { /* Storage may be disabled. */ }
  return 'system'
}

let current = preference()
function apply() {
  const dark = current === 'dark' || (current === 'system' && window.matchMedia?.('(prefers-color-scheme: dark)').matches)
  document.documentElement.dataset.theme = dark ? 'dark' : 'light'
}

export function ThemePicker() {
  const [mode, setMode] = useState(current)
  useEffect(() => {
    const media = window.matchMedia?.('(prefers-color-scheme: dark)')
    apply()
    media?.addEventListener('change', apply)
    return () => media?.removeEventListener('change', apply)
  }, [])
  const Icon = mode === 'dark' ? Moon : mode === 'light' ? Sun : Monitor
  return <label className="relative flex size-10 shrink-0 items-center justify-center rounded-xl border bg-card text-foreground shadow-xs hover:bg-muted focus-within:ring-2 focus-within:ring-ring" title={'Theme · ' + mode}>
    <Icon size={18} aria-hidden />
    <select aria-label="Theme" value={mode} className="absolute inset-0 size-full opacity-0" onChange={event => {
      current = event.target.value as Mode
      setMode(current)
      apply()
      try { localStorage.setItem(key, current) } catch { /* Keep this session's selection. */ }
    }}>
      <option value="system">System</option><option value="light">Light</option><option value="dark">Dark</option>
    </select>
  </label>
}

export function Brand({ compact = false }: { compact?: boolean }) {
  return <span className="inline-flex items-center gap-2.5">
    <img src="/placeflow.svg" width="40" height="40" alt="" />
    {!compact && <strong className="text-[23px] font-bold tracking-[-.05em]">PlaceFlow</strong>}
  </span>
}
