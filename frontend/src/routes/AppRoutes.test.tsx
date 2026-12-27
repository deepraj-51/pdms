import { cleanup, fireEvent, render, screen, within } from '@testing-library/react'
import { MemoryRouter, useLocation } from 'react-router'
import { afterEach, expect, test, vi } from 'vitest'
import { endSession, useSession, type Account } from '@/stores/session'
import { AppRoutes } from './AppRoutes'
import { portals } from './portals'

// Router tests isolate the route boundary. Dashboard tests exercise real queries with a test adapter.
vi.mock('@/features/dashboard/AdminDashboard', () => ({
  default: () => <h1>Placement dashboard</h1>,
}))
vi.mock('@/features/students/Students', () => ({ default: () => <h1>Students</h1> }))
vi.mock('@/features/student-portal/Dashboard', () => ({ default: () => <h1>Student portal</h1> }))
vi.mock('@/features/student-portal/Profile', () => ({ default: () => <h1>My profile</h1> }))
vi.mock('@/features/student-portal/Offers', () => ({ default: () => <h1>My offers</h1> }))
vi.mock('@/features/recruiter-portal/Dashboard', () => ({ default: () => <h1>Recruiter portal</h1> }))
vi.mock('@/features/recruiter-portal/Company', () => ({ default: () => <h1>My company</h1> }))

for (const page of ['accounts', 'audit-logs']) {
  test.each(['STUDENT', 'COMPANY_RECRUITER'] as const)('%s cannot access ' + page, role => {
    visit('/admin/' + page, role)
    expect(screen.getByTestId('path').textContent).toBe('/unauthorized')
  })
}

test.each(['STUDENT', 'COMPANY_RECRUITER'] as const)('%s cannot access placement reports', role => {
  visit('/admin/reports', role)
  expect(screen.getByTestId('path').textContent).toBe('/unauthorized')
})

test.each(['TPO_ADMIN', 'STUDENT'] as const)('%s cannot access the recruiter results workspace', role => {
  visit('/recruiter/rounds?driveId=8', role)
  expect(screen.getByTestId('path').textContent).toBe('/unauthorized')
})

test.each(['TPO_ADMIN', 'COMPANY_RECRUITER'] as const)('%s cannot respond to student offers', role => {
  visit('/student/offers?id=3', role)
  expect(screen.getByTestId('path').textContent).toBe('/unauthorized')
})

const roles = Object.keys(portals) as (keyof typeof portals)[]

function Path() {
  return <output data-testid="path">{useLocation().pathname}</output>
}

test('browser title identifies the current portal without including search parameters', async () => {
  visit('/admin/students?search=private', 'TPO_ADMIN')
  await screen.findByRole('heading', { name: 'Students' })
  expect(document.title).toBe('Students · Placement office · PlaceFlow')
})

function visit(path: string, role?: Account['role'], profileConfigured = true) {
  if (role) useSession.setState({ session: {
    account: { id: 1, email: 'user@example.invalid', role, active: true, profileConfigured },
    token: crypto.randomUUID(), expiresAt: Date.now() + 900000,
  } })
  render(<MemoryRouter initialEntries={[path]}>
    <AppRoutes initial={{ mode: 'login', token: '' }} /><Path />
  </MemoryRouter>)
}

afterEach(() => {
  cleanup()
  endSession()
})

test.each(['/admin/students', '/student/dashboard', '/recruiter/drives', '/account', '/change-password'])(
  'signed-out access to %s redirects to login', path => {
    visit(path)
    expect(screen.getByTestId('path').textContent).toBe('/')
    expect(screen.getByRole('heading', { name: 'Welcome back' })).toBeTruthy()
    expect(screen.queryByRole('navigation')).toBeNull()
  })

test.each(roles)('%s receives the correct home and only its own navigation', async role => {
  visit('/', role)
  const portal = portals[role]
  expect(screen.getByTestId('path').textContent).toBe(portal.base + '/dashboard')
  expect(await screen.findByRole('heading', { name: role === 'TPO_ADMIN' ? 'Placement dashboard' : portal.name })).toBeTruthy()
  const nav = within(screen.getByRole('navigation'))
  expect(nav.getAllByRole('link').map(link => link.getAttribute('href')))
    .toEqual(portal.pages.map(page => portal.base + '/' + page.path))
  expect(nav.getByRole('link', { name: 'Dashboard' }).getAttribute('aria-current')).toBe('page')
  const first = portal.pages[1]!
  fireEvent.click(nav.getByRole('link', { name: first.title }))
  expect(await screen.findByRole('heading', { name: first.title })).toBeTruthy()
  expect(nav.getByRole('link', { name: first.title }).getAttribute('aria-current')).toBe('page')
  fireEvent.click(nav.getByRole('link', { name: 'Dashboard' }))
  expect(screen.getByTestId('path').textContent).toBe(portal.base + '/dashboard')
})

for (const role of roles) {
  test.each(roles.filter(other => other !== role))(role + ' cannot open %s pages', other => {
    visit(portals[other].base + '/dashboard', role)
    expect(screen.getByTestId('path').textContent).toBe('/unauthorized')
    expect(screen.getByRole('heading', { name: 'Access denied' })).toBeTruthy()
    fireEvent.click(screen.getByText('Return home'))
    expect(screen.getByTestId('path').textContent).toBe(portals[role].base + '/dashboard')
  })
}

test.each(['STUDENT', 'COMPANY_RECRUITER', 'TPO_VOLUNTEER'] as const)(
  'incomplete or reserved %s stays on account screen', role => {
    visit('/admin/dashboard', role, false)
    expect(screen.getByTestId('path').textContent).toBe('/account')
    expect(screen.queryByRole('navigation')).toBeNull()
  })

test('sidebar can collapse and mobile dialog closes after navigation', async () => {
  visit('/student', 'STUDENT')
  await screen.findByRole('heading', { name: 'Student portal' })
  fireEvent.click(screen.getByLabelText('Collapse sidebar'))
  expect(screen.getByLabelText('Expand sidebar')).toBeTruthy()
  fireEvent.click(screen.getByLabelText('Open navigation'))
  const drawer = screen.getByRole('dialog')
  fireEvent.click(within(drawer).getByRole('link', { name: 'My offers' }))
  await screen.findByRole('heading', { name: 'My offers' })
  expect(screen.queryByRole('dialog')).toBeNull()
  expect(screen.getByTestId('path').textContent).toBe('/student/offers')
})

test('account menu supports Escape, password cancellation and logout', () => {
  visit('/admin', 'TPO_ADMIN')
  const menu = screen.getByLabelText('Account menu')
  fireEvent.click(menu)
  fireEvent.keyDown(menu, { key: 'Escape' })
  expect(menu.getAttribute('aria-expanded')).toBe('false')
  fireEvent.click(menu)
  fireEvent.click(screen.getByText('Change password'))
  expect(screen.getByTestId('path').textContent).toBe('/change-password')
  fireEvent.click(screen.getByText('Cancel'))
  expect(screen.getByTestId('path').textContent).toBe('/account')
  fireEvent.click(screen.getByText('Sign out'))
  expect(screen.getByTestId('path').textContent).toBe('/')
  expect(screen.queryByRole('navigation')).toBeNull()
})

test.each(['/admin/branches', '/admin/students', '/admin/companies', '/admin/recruiters', '/admin/applications?driveId=8', '/admin/rounds?driveId=8', '/admin/offers'])('student cannot access %s', path => {
  visit(path, 'STUDENT')
  expect(screen.getByRole('heading', { name: 'Access denied' })).toBeTruthy()
})

test.each(['/admin/companies', '/admin/recruiters', '/admin/applications?driveId=8', '/admin/rounds?driveId=8', '/admin/offers?driveId=8'])('recruiter cannot manage the admin directory at %s', path => {
  visit(path, 'COMPANY_RECRUITER')
  expect(screen.getByRole('heading', { name: 'Access denied' })).toBeTruthy()
})

test('unknown paths show a recoverable 404', () => {
  visit('/missing')
  expect(screen.getByText('Page not found')).toBeTruthy()
  fireEvent.click(screen.getByText('Back to sign in'))
  expect(screen.getByLabelText('Email address')).toBeTruthy()
})
