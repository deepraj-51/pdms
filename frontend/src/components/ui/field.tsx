import { useId, type ComponentProps } from 'react'

const control = 'h-10 w-full rounded-lg border border-input bg-card px-3 text-sm placeholder:text-muted-foreground aria-invalid:border-destructive disabled:opacity-60'

export function Input(props: ComponentProps<'input'>) {
  return <input {...props} className={control} />
}

export function Select(props: ComponentProps<'select'>) {
  return <select {...props} className={control} />
}

type FieldProps = {
  label: string
  error?: string
  children: (attributes: {
    id: string
    'aria-invalid': boolean
    'aria-describedby': string | undefined
  }) => React.ReactNode
}

export function Field({ label, error, children }: FieldProps) {
  const id = useId()
  return (
    <div className="grid gap-1.5">
      <label htmlFor={id} className="text-sm font-medium">{label}</label>
      {children({ id, 'aria-invalid': !!error, 'aria-describedby': error ? id + '-error' : undefined })}
      {error && <p role="alert" id={id + '-error'} className="text-sm text-destructive">{error}</p>}
    </div>
  )
}
