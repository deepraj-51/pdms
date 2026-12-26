import { useMutation } from '@tanstack/react-query'
import { Download } from 'lucide-react'
import { api } from '@/api/client'
import { Button } from '@/components/ui/button'
import { Dialog } from '@/components/ui/dialog'
import { Field, Input } from '@/components/ui/field'
import { Failure } from '@/components/shared/directory'
import { csvHeaders, importResult } from './data'

export function ImportStudents({ close, saved }: { close: () => void; saved: (text: string) => void }) {
  const upload = useMutation({
    retry: false,
    mutationFn: async (file: File) => {
      const form = new FormData()
      form.append('file', file)
      const response = await api.post('/students/import', form, { timeout: 300_000 })
      return importResult.parse(response.data)
    },
    onSuccess: result => { if (result.successfulRows) saved('Imported ' + result.successfulRows + ' student profiles') },
  })
  const result = upload.data
  return <Dialog title="Import students" onDismiss={() => { if (!upload.isPending) close() }}>
    {result ? <div className="grid gap-4">
      <p role="status">{result.totalRows} rows · {result.successfulRows} imported · {result.failedRows} failed</p>
      {result.errors.length > 0 && <>
        <p className="text-sm text-muted-foreground">Correct and upload only failed rows. The header is row 1.</p>
        <ul className="max-h-64 divide-y overflow-auto text-sm">
          {result.errors.map((error, i) =>
            <li key={i} className="break-words py-2"><strong>Row {error.rowNumber} · {error.field}</strong><br />{error.message}</li>)}
        </ul>
      </>}
      <Button onClick={close}>Done</Button>
    </div> :
    <form className="grid gap-4" onSubmit={event => {
      event.preventDefault()
      const input = event.currentTarget.elements.namedItem('file')
      if (input instanceof HTMLInputElement && input.files?.[0]) upload.mutate(input.files[0])
    }}>
      <p className="text-sm text-muted-foreground">Upload UTF-8 CSV with active branch codes. Default limits are 1 MB and 1,000 students. Each valid row creates an account and profile. No invitations are sent.</p>
      <a className="flex items-center gap-2 text-sm font-semibold text-primary" download="students.csv"
        href={'data:text/csv;charset=utf-8,' + encodeURIComponent(csvHeaders + '\r\n')}>
        <Download size={16} />Download CSV template
      </a>
      <Field label="CSV file">{p => <Input {...p} name="file" type="file" required accept=".csv,text/csv" disabled={upload.isPending} />}</Field>
      <Failure error={upload.error} />
      {upload.isError && <p className="text-sm">Check the directory before retrying. Some rows may already be saved.</p>}
      <Button type="submit" busy={upload.isPending}>Upload CSV</Button>
    </form>}
  </Dialog>
}
