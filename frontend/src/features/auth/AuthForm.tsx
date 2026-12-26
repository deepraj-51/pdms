import { useState } from 'react'
import { ArrowRight, Eye, EyeOff } from 'lucide-react'
import { useForm } from 'react-hook-form'
import { Button } from '@/components/ui/button'
import { Field, Input } from '@/components/ui/field'
import { errorMessage } from '@/api/client'
import { changePassword, requestReset, setPassword, signIn } from './service'
import { validatePassword, type Mode } from './entry'

const copy = {
  login: ['Welcome back', 'Sign in with your registered email address.', 'Sign in', 'Sign-in failed. Check your email and password.'],
  setup: ['Set your password', 'Use the invitation code sent by the placement office.', 'Set password', 'The invitation is invalid or expired. Request a new invitation.'],
  forgot: ['Forgot password?', 'Enter your registered email to request a reset code.', 'Send reset code', 'Unable to request a reset. Please try again.'],
  reset: ['Reset password', 'Use the latest code from your recovery email.', 'Reset password', 'The reset code is invalid or expired. Request a new one.'],
  change: ['Change password', 'After saving, sign in again on each device.', 'Change password', 'Check your current password and choose a different new password.'],
} as const

type Values = { email: string; password: string; token: string; next: string; confirm: string }
type Props = { mode: Mode; token: string; navigate: (mode: Mode, notice?: string) => void }

export function AuthForm({ mode, token, navigate }: Props) {
  const [title, description, action, fallback] = copy[mode]
  const [visible, show] = useState(false)
  const { register, handleSubmit, setError, getValues, formState: { errors, isSubmitting } } =
    useForm<Values>({ defaultValues: { token } })
  const login = mode === 'login'
  const forgot = mode === 'forgot'
  const submit = handleSubmit(async values => {
    try {
      if (login) await signIn(values.email, values.password)
      else if (forgot) {
        await requestReset(values.email)
        navigate('reset', 'If your account is eligible, a reset code will arrive by email.')
      } else if (mode === 'change') await changePassword(values.password, values.next)
      else {
        await setPassword(mode, values.token.trim(), values.next)
        navigate('login', 'Password saved. Sign in with your new password.')
      }
    } catch (error) {
      setError('root', { message: errorMessage(error, fallback) })
    }
  })

  return (
    <form noValidate onSubmit={submit} className="grid gap-5">
      <div className="mb-2">
        <h1 className="text-3xl font-bold tracking-tight">{title}</h1>
        <p className="mt-2 text-sm text-muted-foreground">{description}</p>
      </div>
      {(login || forgot) && <Field label="Email address" error={errors.email?.message}>{props =>
        <Input {...props} type="email" autoComplete="username" placeholder="you@college.edu"
          {...register('email', { required: 'Enter your email address.', maxLength: { value: 255, message: 'Use at most 255 characters.' },
            pattern: { value: /^[^\s@]+@[^\s@]+\.[^\s@]+$/, message: 'Enter a valid email address.' } })} />}
      </Field>}
      {(login || mode === 'change') && <Field label={login ? 'Password' : 'Current password'} error={errors.password?.message}>{props =>
        <div className="relative [&_input]:pr-12">
          <Input {...props} type={visible ? 'text' : 'password'} autoComplete="current-password"
            placeholder="Enter your password" {...register('password', { required: 'Enter your password.' })} />
          <button type="button" aria-label={visible ? 'Hide password' : 'Show password'}
            onClick={() => show(!visible)} className="absolute inset-y-0 right-0 grid w-11 place-items-center text-muted-foreground">
            {visible ? <EyeOff size={18} /> : <Eye size={18} />}
          </button>
        </div>}
      </Field>}
      {(mode === 'setup' || mode === 'reset') &&
        <Field label={mode === 'setup' ? 'Invitation code' : 'Reset code'} error={errors.token?.message}>{props =>
          <Input {...props} type="password" autoComplete="one-time-code" placeholder="Paste your code"
            {...register('token', { validate: value => /^[A-Za-z0-9_-]{42}[AEIMQUYcgkosw048]$/.test(value.trim()) || 'Enter the complete 43-character code.' })} />}
        </Field>}
      {!login && !forgot && <>
        <Field label="New password" error={errors.next?.message}>{props =>
          <Input {...props} type="password" autoComplete="new-password" placeholder="At least 12 characters"
            {...register('next', { validate: validatePassword })} />}
        </Field>
        <Field label="Confirm new password" error={errors.confirm?.message}>{props =>
          <Input {...props} type="password" autoComplete="new-password"
            {...register('confirm', { validate: value => value === getValues('next') || 'Passwords must match.' })} />}
        </Field>
      </>}
      {login && <button className="-mt-2 justify-self-end text-sm font-semibold text-primary hover:underline"
        disabled={isSubmitting} type="button" onClick={() => navigate('forgot')}>Forgot password?</button>}
      {errors.root && <p role="alert" className="rounded-lg bg-rose-50 p-3 text-sm text-destructive">{errors.root.message}</p>}
      <Button type="submit" busy={isSubmitting} className="min-h-12">{action}<ArrowRight size={17} /></Button>
      {login ? <p className="mt-2 border-t pt-6 text-center text-sm text-muted-foreground">
        Have an invitation?{' '}
        <button type="button" disabled={isSubmitting} className="font-semibold text-primary hover:underline"
          onClick={() => navigate('setup')}>Set up password</button>
      </p> : <div className="flex flex-wrap justify-center gap-4 text-sm font-semibold text-primary">
        {forgot && <button type="button" disabled={isSubmitting} onClick={() => navigate('reset')}>I have a code</button>}
        {mode === 'reset' && <button type="button" disabled={isSubmitting} onClick={() => navigate('forgot')}>Request new code</button>}
        <button type="button" disabled={isSubmitting} onClick={() => navigate('login')}>{mode === 'change' ? 'Cancel' : 'Back to sign in'}</button>
      </div>}
    </form>
  )
}
