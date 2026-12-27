import { useNavigate } from 'react-router'
import { useState } from 'react'
import { LogOut, ShieldCheck } from 'lucide-react'
import { Brand, ThemePicker } from '@/components/ui/appearance'
import { Button } from '@/components/ui/button'
import { Badge } from '@/components/ui/badge'
import { endSession, useSession, type Account } from '@/stores/session'
import { errorMessage } from '@/api/client'
import { AuthForm } from './AuthForm'
import { Campus } from './Campus'
import { refreshAccount } from './service'
import type { Mode } from './entry'

export const roles = {
  TPO_ADMIN: 'Placement administrator',
  COMPANY_RECRUITER: 'Company recruiter',
  STUDENT: 'Student',
  TPO_VOLUNTEER: 'Volunteer',
}

export function AccountPanel({ account, change }: { account: Account; change: () => void }) {
  const [busy, setBusy] = useState(false)
  const [feedback, setFeedback] = useState('')
  const reserved = account.role === 'TPO_VOLUNTEER'
  const pending = !account.profileConfigured
  return (
    <div className="grid gap-5">
      <div><Badge tone="success">Signed in</Badge></div>
      <h1 className="text-3xl font-bold tracking-tight">{reserved ? 'Role unavailable' : pending ? 'Profile pending' : 'Your account'}</h1>
      <div className="rounded-xl border bg-muted p-4">
        <p className="font-semibold">{roles[account.role]}</p>
        <p className="mt-1 break-all text-sm text-muted-foreground">{account.email}</p>
      </div>
      <p className="text-sm text-muted-foreground">{reserved ? 'Volunteer access is not supported. Contact the placement office.'
        : pending ? 'Contact the placement office to link your profile. Refresh your account once it is ready.'
        : 'Your account is active. Signing out or reloading ends your local session.'}</p>
      <Button busy={busy} onClick={async () => {
        setBusy(true)
        setFeedback('')
        try {
          await refreshAccount()
          setFeedback('Account refreshed.')
        } catch (error) {
          setFeedback(errorMessage(error, 'Unable to refresh your account.'))
        } finally {
          setBusy(false)
        }
      }}>Refresh account</Button>
      {feedback && <p role="status" className="text-sm">{feedback}</p>}
      <Button disabled={busy} variant="outline" onClick={change}>Change password</Button>
      <Button variant="ghost" onClick={() => endSession('You signed out.')}><LogOut size={16} />Sign out</Button>
    </div>
  )
}

export function AuthPage({ mode, token }: { mode: Mode; token: string }) {
  const notice = useSession(state => state.notice)
  const go = useNavigate()
  const navigate = (next: Mode, message = '') => {
    useSession.setState({ notice: message })
    go(next === 'login' ? '/' : '/' + next + '-password', { replace: true })
  }
  return (
    <main className="relative grid min-h-dvh bg-card max-lg:grid-rows-[auto_1fr] lg:grid-cols-2 lg:p-4">
      <div className="absolute top-6 right-6 z-10"><ThemePicker /></div>
      <aside className="campus relative isolate flex flex-col overflow-hidden p-6 text-white lg:min-h-[max(720px,52vw)] lg:rounded-[28px] lg:p-[4vw]">
        <Brand />
        <div className="relative z-10 mt-[clamp(50px,10vh,140px)] hidden lg:block">
          <p className="flex items-center gap-3 text-xs font-semibold uppercase tracking-[.2em] text-teal-200"><span className="h-px w-8 bg-current" />Campus recruitment</p>
          <p className="mt-5 text-[clamp(40px,4.25vw,80px)] font-semibold leading-[1.06] tracking-[-.055em]">Where talent<br />meets <span className="text-teal-200">opportunity.</span></p>
        </div>
        <div className="hidden lg:block"><Campus /></div>
      </aside>
      <section aria-label="Account access" className="flex items-center justify-center px-6 py-10 max-lg:self-start lg:py-16">
        <div className="auth-panel w-full max-w-sm">
          {notice && <p role="status" className="mb-5 rounded-lg bg-secondary p-3 text-sm text-secondary-foreground">{notice}</p>}
          <AuthForm key={mode} mode={mode} token={token} navigate={navigate} />
          <p className="mt-10 flex items-center justify-center gap-2 text-xs text-muted-foreground">
            <ShieldCheck size={16} />For authorized campus users only
          </p>
        </div>
      </section>
    </main>
  )
}
