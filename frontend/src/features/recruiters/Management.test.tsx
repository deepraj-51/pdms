import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { AxiosError } from 'axios'
import { MemoryRouter } from 'react-router'
import { afterEach, expect, test, vi } from 'vitest'
import { api } from '@/api/client'
import { endSession, useSession } from '@/stores/session'
import Companies from '@/features/companies/Companies'
import { validWebsite } from '@/features/companies/data'
import Recruiters from './Recruiters'
import { RecruiterForm } from './RecruiterForm'

const createdAt = '2026-05-01T00:00:00Z'
const company = { id: 4, name: 'Atlas', website: 'https://example.invalid', createdAt, updatedAt: createdAt }
const account = { id: 95, email: 'campus@example.invalid', role: 'COMPANY_RECRUITER',
  active: true, profileConfigured: true, passwordConfigured: false }
const profile = { id: 12, userId: account.id, email: account.email, designation: 'Lead',
  createdAt, companyId: company.id, companyName: company.name }
const page = (row: unknown) => ({ content: [row], totalElements: 1, page: 0, size: 10 })
const original = api.defaults.adapter
const client = new QueryClient()
type Call = { method: string; path: string; body: unknown; params: Record<string, unknown> }

function mount(view: React.ReactNode, handler: (request: Call) => unknown = () => undefined, url = '/') {
  const calls: Call[] = []
  useSession.setState({ session: {
    account: { id: 1, role: 'TPO_ADMIN', email: 'office@example.invalid', active: true, profileConfigured: true },
    token: crypto.randomUUID(), expiresAt: Date.now() + 900000,
  } })
  api.defaults.adapter = async config => {
    const request = { method: config.method!, path: config.url!, params: config.params,
      body: typeof config.data === 'string' ? JSON.parse(config.data) : config.data }
    calls.push(request)
    const defaults: Record<string, unknown> = {
      '/companies': page(company), '/companies/4': company, '/recruiters': page(profile),
      '/recruiters/12': profile, '/users': page(account),
    }
    const data = handler(request) ?? defaults[request.path]
    const response = { data, config, status: 200, statusText: '', headers: {} }
    if (data === 409) throw new AxiosError('Conflict', undefined, config, undefined,
      { ...response, status: 409, data: { detail: 'Company conflict' } })
    return response
  }
  render(<QueryClientProvider client={client}><MemoryRouter initialEntries={[url]}>{view}</MemoryRouter></QueryClientProvider>)
  return calls
}
afterEach(() => {
  cleanup()
  client.clear()
  api.defaults.adapter = original
  endSession()
})
const click = (label: string) => fireEvent.click(screen.getByText(label))
const change = (label: string, value: string) => fireEvent.change(screen.getByLabelText(label), { target: { value } })

test('company form blocks unsafe links and normalizes a blank website', async () => {
  for (const value of ['javascript:alert(1)', 'ftp://example.invalid', 'https://user@example.invalid']) {
    expect(validWebsite(value)).toBe(false)
  }
  const calls = mount(<Companies />, c => c.method === 'post' ? company : undefined)
  click('Add company')
  change('Company name', ' Atlas ')
  change('Website (optional)', 'ftp://example.invalid')
  click('Save company')
  expect(screen.getByRole('alert')).toBeTruthy()
  expect(calls.some(c => c.method === 'post')).toBe(false)
  change('Website (optional)', '')
  click('Save company')
  await screen.findByText('Atlas created')
  expect(calls.find(c => c.method === 'post')).toMatchObject({ path: '/companies', body: { name: 'Atlas', website: null } })
})

test('company details include a scoped recruiter link and update by ID', async () => {
  const calls = mount(<Companies />)
  fireEvent.click(await screen.findByText('Atlas'))
  fireEvent.click(await screen.findByText('Edit company'))
  change('Company name', 'Atlas Labs')
  click('Save company')
  await waitFor(() => expect(calls.find(c => c.method === 'put')).toMatchObject({
    path: '/companies/4', body: { name: 'Atlas Labs', website: company.website },
  }))
  await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull())
  expect(screen.getByText('Recruiters').closest('a')?.getAttribute('href')).toBe('/admin/recruiters?companyId=4')
})

test('recruiter filtering combines company ID, search and sort', async () => {
  const calls = mount(<Recruiters />, undefined, '/admin/recruiters?companyId=4')
  await screen.findByText(account.email)
  change('Search email, company or designation', 'Lead')
  change('Sort by', 'designation')
  click('Apply')
  await waitFor(() => expect(calls.at(-1)?.params).toMatchObject({
    search: 'Lead', companyId: 4, sortBy: 'designation', page: 0,
  }))
  click('Reset')
  await waitFor(() => expect(calls.at(-1)?.params).not.toHaveProperty('companyId'))
})

test('a profile conflict preserves the new recruiter account and avoids a second account request', async () => {
  const done = vi.fn()
  let attempts = 0
  const calls = mount(<RecruiterForm initialCompany={company} done={done} close={vi.fn()} />, c => {
    if (c.path === '/users') return { ...account, profileConfigured: false }
    if (c.path === '/recruiters') return ++attempts === 1 ? 409 : profile
  })
  change('Recruiter email', account.email)
  change('Designation (optional)', 'Lead')
  click('Create recruiter')
  await screen.findByText('Company conflict')
  click('Create recruiter')
  await waitFor(() => expect(done).toHaveBeenCalledWith(profile))
  expect(calls.map(c => c.path)).toEqual(['/users', '/recruiters', '/recruiters'])
  expect(calls[0]?.body).toEqual({ email: account.email, role: 'COMPANY_RECRUITER' })
  expect(calls[2]?.body).toEqual({ companyId: 4, userId: 95, designation: 'Lead' })
})

test('an existing account requires explicit selection and is never recreated', async () => {
  const done = vi.fn()
  const calls = mount(<RecruiterForm done={done} close={vi.fn()} />, c => {
    if (c.path === '/users') return page({ ...account, profileConfigured: false })
    if (c.method === 'post') return profile
  })
  fireEvent.click(await screen.findByText(company.name))
  click('Existing account')
  fireEvent.click(await screen.findByText(account.email))
  click('Create recruiter')
  await waitFor(() => expect(done).toHaveBeenCalledWith(profile))
  expect(calls.find(c => c.path === '/users')?.params).toMatchObject({
    active: true, profileConfigured: false, role: 'COMPANY_RECRUITER',
  })
  expect(calls.filter(c => c.method === 'post').map(c => c.path)).toEqual(['/recruiters'])
})

test('editing a recruiter uses the profile ID and keeps the form open on conflict', async () => {
  const calls = mount(<RecruiterForm profile={profile} close={vi.fn()} done={vi.fn()} />, c =>
    c.method === 'put' ? 409 : page({ ...company, name: 'New partner', id: 8 }))
  click('Change company')
  fireEvent.click(await screen.findByText('New partner'))
  click('Save changes')
  await screen.findByText('Company conflict')
  expect(calls.at(-1)).toMatchObject({ method: 'put', path: '/recruiters/12', body: { companyId: 8, designation: 'Lead' } })
  expect(screen.getByLabelText('Designation (optional)')).toBeTruthy()
})

test('invitation requires confirmation and uses the linked account ID', async () => {
  const calls = mount(<Recruiters />)
  fireEvent.click(await screen.findByText(account.email))
  fireEvent.click(await screen.findByText('Send invitation'))
  expect(calls.some(c => c.method === 'post')).toBe(false)
  click('Send email')
  await screen.findByText('Invitation sent to ' + account.email)
  expect(calls.find(c => c.method === 'post')?.path).toBe('/auth/invitations/95')
})

test.each([{ active: false }, { passwordConfigured: true }])('ineligible accounts cannot be invited %o', async flags => {
  mount(<Recruiters />, c => c.path === '/users' ? page({ ...account, ...flags }) : undefined)
  fireEvent.click(await screen.findByText(account.email))
  await screen.findByText(flags.active === false ? 'Inactive' : 'Password configured')
  expect(screen.queryByText('Send invitation')).toBeNull()
})

test('a different directory result never authorizes an invitation', async () => {
  mount(<Recruiters />, c => c.path === '/users' ? page({ ...account, id: 123 }) : undefined)
  fireEvent.click(await screen.findByText(account.email))
  await screen.findByRole('alert')
  expect(screen.queryByText('Send invitation')).toBeNull()
})
