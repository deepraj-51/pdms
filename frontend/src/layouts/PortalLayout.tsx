import { Fragment, useEffect, useRef, useState } from 'react'
import { Link, NavLink, Outlet, useLocation } from 'react-router'
import * as Dialog from '@radix-ui/react-dialog'
import { ChevronDown, KeyRound, LogOut, Menu, PanelLeftClose, PanelLeftOpen, UserRound, X } from 'lucide-react'
import { Brand, ThemePicker } from '@/components/ui/appearance'
import { roles } from '@/features/auth/AuthApp'
import { endSession, type Account } from '@/stores/session'
import { home, type Portal } from '@/routes/portals'
import { cn } from '@/utils/cn'
import { PageBoundary } from './PageBoundary'

function Navigation({ portal, compact = false, close }: {
  portal: Portal; compact?: boolean; close?: () => void
}) {
  return (
    <div className="flex h-full flex-col bg-linear-to-b from-[#141c38] to-[#0b1226] text-white">
      <Link to={home(portal)} onClick={close} aria-label="PlaceFlow home"
        className="flex min-h-20 items-center gap-3 border-b border-white/10 px-5">
        <Brand compact={compact} />
      </Link>
      <nav aria-label="Main navigation" className="flex-1 space-y-1 overflow-y-auto p-3 [scrollbar-color:#656798_transparent] [scrollbar-width:thin]">
        {portal.pages.map(({ path, title, icon: Icon, group }, index) => (
          <Fragment key={path}>
            {group !== portal.pages[index - 1]?.group && (compact
              ? index > 0 && <hr className="my-3 border-white/15" />
              : <p className="px-3 pb-2 pt-4 text-[11px] font-semibold uppercase tracking-[.14em] text-indigo-200">{group}</p>)}
            <NavLink to={portal.base + '/' + path} onClick={close} title={title} aria-label={title}
              className={({ isActive }) => cn('flex min-h-11 items-center gap-3 rounded-lg px-3 text-sm font-medium',
                'transition-colors', compact && 'justify-center', isActive ? 'bg-indigo-600 text-white shadow-md shadow-indigo-950/30' : 'text-slate-300 hover:bg-white/10 hover:text-white')}>
              <Icon size={18} />{!compact && title}
            </NavLink>
          </Fragment>
        ))}
      </nav>
    </div>
  )
}

function MobileMenu({ portal }: { portal: Portal }) {
  const [open, setOpen] = useState(false)
  const location = useLocation()
  useEffect(() => {
    const desktop = window.matchMedia?.('(min-width: 1024px)')
    const close = () => setOpen(false)
    desktop?.addEventListener('change', close)
    return () => desktop?.removeEventListener('change', close)
  }, [])
  useEffect(() => setOpen(false), [location])
  return (
    <Dialog.Root open={open} onOpenChange={setOpen}>
      <Dialog.Trigger aria-label="Open navigation" className="rounded-lg p-2 hover:bg-muted lg:hidden"><Menu size={21} /></Dialog.Trigger>
      <Dialog.Portal>
        <Dialog.Overlay className="fixed inset-0 z-40 bg-slate-950/40" />
        <Dialog.Content aria-describedby={undefined} className="fixed inset-y-0 left-0 z-50 w-[min(85vw,18rem)]">
          <Dialog.Title className="sr-only">Portal navigation</Dialog.Title>
          <Dialog.Close aria-label="Close navigation" className="absolute right-4 top-5 rounded-lg p-2 text-white hover:bg-white/10"><X size={22} /></Dialog.Close>
          <Navigation portal={portal} close={() => setOpen(false)} />
        </Dialog.Content>
      </Dialog.Portal>
    </Dialog.Root>
  )
}

function ProfileMenu({ account }: { account: Account }) {
  const [open, setOpen] = useState(false)
  const root = useRef<HTMLDivElement>(null)
  const trigger = useRef<HTMLButtonElement>(null)
  useEffect(() => {
    if (!open) return
    const outside = (e: PointerEvent) => {
      if (!root.current?.contains(e.target as Node)) setOpen(false)
    }
    document.addEventListener('pointerdown', outside)
    return () => document.removeEventListener('pointerdown', outside)
  }, [open])
  const item = 'flex w-full items-center gap-3 rounded-lg p-3 text-sm hover:bg-muted'
  return (
    <div ref={root} className="relative min-w-0 shrink-0"
      onBlur={e => { if (!e.currentTarget.contains(e.relatedTarget)) setOpen(false) }}
      onKeyDown={e => {
        if (e.key === 'Escape') {
          setOpen(false)
          trigger.current?.focus()
        }
      }}>
      <button ref={trigger} aria-label="Account menu" aria-expanded={open} aria-controls={open ? 'profile-links' : undefined}
        className="flex max-w-full items-center gap-2 rounded-lg p-1.5 text-left hover:bg-muted" onClick={() => setOpen(!open)}>
        <span className="grid size-9 shrink-0 place-items-center rounded-full bg-secondary font-semibold uppercase text-secondary-foreground">{account.email[0]}</span>
        <span className="hidden min-w-0 sm:block">
          <span className="block max-w-52 truncate text-sm font-semibold">{account.email}</span>
          <span className="block text-xs text-muted-foreground">{roles[account.role]}</span>
        </span>
        <ChevronDown size={16} />
      </button>
      {open && <div id="profile-links" className="absolute right-0 top-full mt-2 w-[min(17rem,88vw)] rounded-xl border bg-card p-2 shadow-lg">
        <p className="break-all border-b p-3 text-xs text-muted-foreground">{account.email}</p>
        <Link className={item} to="/account" onClick={() => setOpen(false)}><UserRound size={17} />My account</Link>
        <Link className={item} to="/change-password" onClick={() => setOpen(false)}><KeyRound size={17} />Change password</Link>
        <button className={cn(item, 'text-destructive')} onClick={() => endSession('You signed out.')}><LogOut size={17} />Sign out</button>
      </div>}
    </div>
  )
}

export function PortalLayout({ account, portal }: { account: Account; portal: Portal | null }) {
  const [compact, setCompact] = useState(false)
  const { pathname } = useLocation()
  const main = useRef<HTMLElement>(null)
  useEffect(() => {
    main.current?.focus({ preventScroll: true })
    document.documentElement.scrollTop = 0
  }, [pathname])
  return (
    <div className="flex min-h-dvh">
      <a className="sr-only focus:not-sr-only focus:fixed focus:z-50 focus:bg-card focus:p-3" href="#content">Skip to content</a>
      {portal && <aside className={cn('sticky top-0 hidden h-dvh shrink-0 lg:block', compact ? 'w-20' : 'w-64')}>
        <Navigation portal={portal} compact={compact} />
      </aside>}
      <div className="min-w-0 flex-1">
        <header className="sticky top-0 z-30 flex min-h-20 items-center gap-2 border-b bg-card px-3 sm:gap-4 sm:px-7">
          {portal && <>
            <MobileMenu portal={portal} />
            <button className="hidden rounded-lg p-2 hover:bg-muted lg:block" aria-label={compact ? 'Expand sidebar' : 'Collapse sidebar'} onClick={() => setCompact(!compact)}>
              {compact ? <PanelLeftOpen size={20} /> : <PanelLeftClose size={20} />}
            </button>
          </>}
          <Link to={home(portal)} className="mr-auto truncate text-sm font-semibold tracking-tight sm:text-base">{portal?.name ?? 'PlaceFlow'}</Link>
          <ThemePicker />
          <ProfileMenu key={pathname} account={account} />
        </header>
        <main id="content" ref={main} tabIndex={-1} className="mx-auto max-w-7xl p-3 outline-none sm:p-8">
          <PageBoundary key={pathname}><Outlet /></PageBoundary>
        </main>
      </div>
    </div>
  )
}
