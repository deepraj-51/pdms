import { Link } from 'react-router'
import { ArrowRight, ChevronRight, Construction, ShieldAlert, MapPinOff } from 'lucide-react'
import { Campus } from '@/features/auth/Campus'
import { Card } from '@/components/ui/card'
import { home, type Page, type Portal } from '@/routes/portals'

export function Workspace({ portal, page }: { portal: Portal; page: Page }) {
  if (page.path !== 'dashboard') {
    return (
      <Card className="grid justify-items-center gap-4 px-5 py-16 text-center">
        <span className="rounded-2xl bg-secondary p-4 text-primary"><page.icon size={30} /></span>
        <h1 className="text-2xl font-bold">{page.title}</h1>
        <p className="text-muted-foreground">{page.description}</p>
        <p className="inline-flex items-center gap-2 text-sm text-muted-foreground"><Construction size={16} />This section is in development.</p>
        <Link className="mt-2 font-semibold text-primary hover:underline" to={home(portal)}>Back to dashboard</Link>
      </Card>
    )
  }

  return (
    <div className="space-y-8">
      <section className="relative isolate overflow-hidden rounded-2xl bg-linear-to-r from-[#202358] via-[#4142a2] to-[#7471cf] px-7 py-10 text-white sm:px-9">
        <div className="relative z-10 sm:max-w-[65%]">
          <p className="mb-3 text-xs font-semibold uppercase tracking-[.18em] text-indigo-200">Campus recruitment</p>
          <h1 className="text-3xl font-bold tracking-tight sm:text-4xl">{portal.name}</h1>
          <p className="mt-3 text-sm leading-6 text-indigo-100">Choose a section below or open your account settings.</p>
        </div>
        <div className="absolute inset-y-0 right-0 hidden w-[36%] max-w-[345px] overflow-hidden sm:block [&_svg]:h-auto">
          <Campus />
        </div>
      </section>
      <section aria-label="Quick links">
        <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
          <h2 className="text-xl font-semibold tracking-tight">Quick links</h2>
          <Link className="flex items-center gap-1 text-sm font-semibold text-primary hover:underline" to="/account">My account <ArrowRight size={16} /></Link>
        </div>
        <div className="grid gap-4 md:grid-cols-2 xl:grid-cols-3">
          {portal.pages.slice(1).map(item =>
            <Link key={item.path} to={portal.base + '/' + item.path}
              className="group rounded-2xl border bg-card p-5 transition hover:border-primary/50 hover:shadow-sm">
              <div className="mb-4 flex items-center justify-between">
                <span className="rounded-xl bg-secondary p-2.5 text-primary"><item.icon size={21} /></span>
                <ChevronRight size={17} className="text-slate-400 group-hover:text-primary" />
              </div>
              <h3 className="font-semibold">{item.title}</h3>
              <p className="mt-1 text-sm leading-5 text-muted-foreground">{item.description}</p>
            </Link>)}
        </div>
      </section>
    </div>
  )
}

export function RouteError({ forbidden = false, back }: { forbidden?: boolean; back: string }) {
  const Icon = forbidden ? ShieldAlert : MapPinOff
  return (
    <section className="grid min-h-[60vh] place-content-center justify-items-center gap-4 p-6 text-center">
      <Icon className="text-primary" size={44} />
      <p className="font-bold text-primary">{forbidden ? '403' : '404'}</p>
      <h1 className="text-3xl font-bold">{forbidden ? 'Access denied' : 'Page not found'}</h1>
      <p className="text-muted-foreground">{forbidden ? 'This section belongs to another role.' : 'Check the address or return home.'}</p>
      <Link to={back} className="rounded-lg bg-primary px-5 py-3 text-sm font-semibold text-primary-foreground">{back === '/' ? 'Back to sign in' : 'Return home'}</Link>
    </section>
  )
}
