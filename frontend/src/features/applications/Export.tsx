import { useEffect, useRef, useState } from 'react'
import { Download } from 'lucide-react'
import { api } from '@/api/client'
import { Button } from '@/components/ui/button'
import { Failure } from '@/components/shared/directory'

export function Export({ path, driveId, params }: {
  path: string; driveId: number; params: Record<string, string | number | boolean>
}) {
  const active = useRef<AbortController | null>(null)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<unknown>()
  useEffect(() => () => active.current?.abort(), [])

  async function download() {
    const controller = new AbortController()
    active.current = controller
    setBusy(true)
    setError(undefined)
    try {
      const filters = { ...params }
      delete filters.page
      delete filters.size
      const response = await api.get<Blob>(path + '/export', {
        params: filters, responseType: 'blob', timeout: 60000, signal: controller.signal,
      })
      if (controller.signal.aborted) return
      if (response.data.type.split(';')[0] !== 'text/csv') throw new Error('Unexpected file type')
      const link = document.createElement('a')
      link.href = URL.createObjectURL(response.data)
      link.download = 'drive-' + driveId + '-applicants.csv'
      try {
        link.click()
      } finally {
        window.setTimeout(() => URL.revokeObjectURL(link.href), 1000)
      }
    } catch (cause) {
      if (!controller.signal.aborted) setError(cause)
    } finally {
      setBusy(false)
    }
  }

  return <div className="grid gap-2">
    <div className="flex flex-wrap items-center justify-between gap-3">
      <p className="text-sm text-muted-foreground">CSV uses applied filters across all pages.
        {!params.status && ' Withdrawals are excluded by default. Apply the Withdrawn filter to export them.'}</p>
      <Button variant="outline" busy={busy} onClick={() => void download()}><Download size={16} />Export CSV</Button>
    </div>
    <Failure error={error} />
  </div>
}
