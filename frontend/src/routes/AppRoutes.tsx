import { lazy, Suspense, useEffect, useState } from 'react'
import { LoadingState } from '@/components/shared/States'
import { Navigate, Route, Routes, useLocation, useNavigate } from 'react-router'
import { AccountPanel, AuthPage } from '@/features/auth/AuthApp'
import { AuthForm } from '@/features/auth/AuthForm'
import type { Mode } from '@/features/auth/entry'
import { PortalLayout } from '@/layouts/PortalLayout'
import { RouteError, Workspace } from '@/layouts/Workspace'
import { checkExpiry, useSession } from '@/stores/session'
import { home, portalFor, portals, type Portal } from './portals'

const AdminDashboard = lazy(() => import('@/features/dashboard/AdminDashboard'))
const Branches = lazy(() => import('@/features/branches/Branches'))
const Students = lazy(() => import('@/features/students/Students'))
const Companies = lazy(() => import('@/features/companies/Companies'))
const Recruiters = lazy(() => import('@/features/recruiters/Recruiters'))

const recruiterPages: Record<string, React.ComponentType | undefined> = {
  dashboard: lazy(() => import('@/features/recruiter-portal/Dashboard')),
  company: lazy(() => import('@/features/recruiter-portal/Company')),
  drives: lazy(() => import('@/features/recruiter-portal/Drives')),
  applications: lazy(() => import('@/features/recruiter-portal/Applicants')),
  rounds: lazy(() => import('@/features/recruiter-portal/Rounds')),
  offers: lazy(() => import('@/features/recruiter-portal/Offers')),
}

const studentPages: Record<string, React.ComponentType | undefined> = {
  dashboard: lazy(() => import('@/features/student-portal/Dashboard')),
  profile: lazy(() => import('@/features/student-portal/Profile')),
  drives: lazy(() => import('@/features/student-portal/Drives')),
  applications: lazy(() => import('@/features/student-portal/Applications')),
  rounds: lazy(() => import('@/features/student-portal/Rounds')),
  offers: lazy(() => import('@/features/student-portal/Offers')),
}

const adminPages: Record<string, React.ComponentType | undefined> = {
  accounts: lazy(() => import('@/features/administration/Accounts')),
  'audit-logs': lazy(() => import('@/features/administration/AuditLogs')),
  dashboard: AdminDashboard, branches: Branches, students: Students,
  companies: Companies, recruiters: Recruiters, drives: lazy(() => import('@/features/drives/Drives')),
  applications: lazy(() => import('@/features/applications/Applications')),
  rounds: lazy(() => import('@/features/rounds/Rounds')),
  offers: lazy(() => import('@/features/offers/Offers')),
  reports: lazy(() => import('@/features/reports/Reports')),
}

function RequireSession() {
  const session = useSession(state => state.session)
  if (!session || session.expiresAt <= Date.now()) return <Navigate replace to="/" />
  return <PortalLayout account={session.account} portal={portalFor(session.account)} />
}

function RoleGate({ allowed, children }: { allowed: Portal; children: React.ReactNode }) {
  const session = useSession(state => state.session)
  if (!session) return <Navigate replace to="/" />
  const portal = portalFor(session.account)
  if (!portal) return <Navigate replace to="/account" />
  return portal === allowed ? children : <Navigate replace to="/unauthorized" />
}

function AccountPage({ change = false }: { change?: boolean }) {
  const account = useSession(state => state.session?.account)
  const go = useNavigate()
  if (!account) return null
  return (
    <section className="mx-auto max-w-lg rounded-2xl border bg-card p-6 sm:p-9">
      {change
        ? <AuthForm mode="change" token="" navigate={() => go('/account', { replace: true })} />
        : <AccountPanel account={account} change={() => go('/change-password')} />}
    </section>
  )
}

type Entry = { mode: Mode; token: string }
const publicPaths = { login: '/', setup: '/setup-password', reset: '/reset-password', forgot: '/forgot-password' } as const

const titles = new Map<string, string>([
  ['/', 'Sign in'], ['/setup-password', 'Set password'], ['/reset-password', 'Reset password'],
  ['/forgot-password', 'Forgot password'], ['/account', 'My account'],
  ['/change-password', 'Change password'], ['/unauthorized', 'Access denied'],
])
for (const portal of Object.values(portals)) {
  for (const page of portal.pages) titles.set(portal.base + '/' + page.path, page.title + ' · ' + portal.name)
}

export function AppRoutes({ initial }: { initial: Entry }) {
  const session = useSession(state => state.session)
  const { pathname } = useLocation()
  const [code, setCode] = useState(initial.token)
  const destination = session ? home(portalFor(session.account)) : '/'

  useEffect(() => {
    document.title = (titles.get(pathname.replace(/\/$/, '') || '/') ?? 'Page unavailable') + ' · PlaceFlow'
  }, [pathname])

  useEffect(() => {
    if (initial.mode === 'change' || pathname !== publicPaths[initial.mode]) setCode('')
  }, [initial.mode, pathname])

  useEffect(() => {
    if (!session) return
    checkExpiry()
    const timer = window.setTimeout(checkExpiry, Math.max(0, session.expiresAt - Date.now()))
    window.addEventListener('focus', checkExpiry)
    document.addEventListener('visibilitychange', checkExpiry)
    return () => {
      window.clearTimeout(timer)
      window.removeEventListener('focus', checkExpiry)
      document.removeEventListener('visibilitychange', checkExpiry)
    }
  }, [session])

  return (
    <Routes>
      {Object.entries(publicPaths).map(([mode, path]) =>
        <Route key={mode} path={path} element={session ? <Navigate to={destination} replace />
          : <AuthPage mode={mode as Mode} token={mode === initial.mode ? code : ''} />} />)}
      <Route path="/login" element={<Navigate to={destination} replace />} />
      <Route element={<RequireSession />}>
        <Route path="/account" element={<AccountPage />} />
        <Route path="/change-password" element={<AccountPage change />} />
        <Route path="/unauthorized" element={<RouteError forbidden back={destination} />} />
        {Object.values(portals).map(portal =>
          <Route key={portal.base} path={portal.base}>
            <Route index element={<Navigate to={home(portal)} replace />} />
            {portal.pages.map(page => {
              const Screen = portal === portals.TPO_ADMIN ? adminPages[page.path]
                : portal === portals.STUDENT ? studentPages[page.path]
                  : portal === portals.COMPANY_RECRUITER ? recruiterPages[page.path] : undefined
              return <Route key={page.path} path={page.path} element={
                <RoleGate allowed={portal}>
                  {Screen
                    ? <Suspense fallback={<LoadingState label="Loading section" />}><Screen /></Suspense>
                    : <Workspace portal={portal} page={page} />}
                </RoleGate>
              } />
            })}
          </Route>)}
      </Route>
      <Route path="*" element={<main><RouteError back={destination} /></main>} />
    </Routes>
  )
}
