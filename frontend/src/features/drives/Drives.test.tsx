import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { afterEach, expect, test } from 'vitest'
import { MemoryRouter, useLocation } from 'react-router'
import { api } from '@/api/client'
import { useSession, endSession } from '@/stores/session'
import Drives from './Drives'
import { localTime, type Status } from './data'

const adapter = api.defaults.adapter
const client = new QueryClient()
function CurrentPath() {
  const location = useLocation()
  return <span>{location.pathname}{location.search}</span>
}
const deadline = '2099-01-18T12:30:00Z'
const drive = {
  id: 2, companyId: 3, companyName: 'Atlas', jobRole: 'Engineer', driveType: 'FULL_TIME',
  batchYear: 2027, minCgpa: 7, maxBacklogs: 0, ctcLpa: 12, apply2nMinus1Rule: true,
  branchCodes: ['CS'], recruiterIds: [9], acceptingApplications: false, deadline,
}
const page = (item: unknown) => ({ content: [item], size: 10, page: 0, totalElements: 1 })
function mount(status: Status = 'DRAFT', eligible = false) {
  const row = { ...drive, status }
  const data: Record<string, unknown> = {
    '/drives': page(row), '/drives/2': row,
    '/companies': page({ id: 3, name: 'Atlas', createdAt: deadline, updatedAt: deadline }),
    '/branches/options': [{ code: 'CS', name: 'Computing' }],
    '/recruiters': page({ id: 7, email: 'hr@example.invalid', userId: 83, companyId: 3, companyName: 'Atlas', createdAt: deadline }),
    '/students': page({ id: 4, userId: 44, fullName: 'A Student', rollNo: 'R1', email: 'a@example.invalid',
      active: true, passwordConfigured: true, verified: true, batchYear: 2027, cgpa: 8, backlogs: 0, branchCode: 'CS', branchName: 'Computing' }),
    '/drives/2/students/4/eligibility': { eligible, reasons: eligible ? [] : [
      { code: 'PLACEMENT_POLICY_FAILED', message: 'Must exceed 13 LPA' },
      { code: 'ALREADY_APPLIED', message: 'Already applied' },
    ] },
  }
  useSession.setState({ session: { token: crypto.randomUUID(), expiresAt: Date.now() + 900000,
    account: { id: 1, role: 'TPO_ADMIN', email: 'admin@example.invalid', active: true, profileConfigured: true } } })
  const writes: unknown[] = []
  api.defaults.adapter = async config => {
    if (config.method !== 'get') writes.push([config.method, config.url, JSON.parse(config.data)])
    return { config, data: config.method === 'get' ? data[config.url!] : row, status: 200, statusText: '', headers: {} }
  }
  render(<MemoryRouter initialEntries={['/admin/drives']}>
    <QueryClientProvider client={client}><Drives /><CurrentPath /></QueryClientProvider>
  </MemoryRouter>)
  return writes
}
afterEach(() => {
  cleanup()
  api.defaults.adapter = adapter
  client.clear()
  endSession()
})
async function click(text: string) {
  fireEvent.click(await screen.findByText(text))
}
test('links the current drive to its application directory', async () => {
  mount()
  await click('Manage')
  await click('View applicants')
  await screen.findByText('/admin/applications?driveId=2')
})
test('requires branches and omits CTC on internship creation', async () => {
  const writes = mount()
  await click('New drive')
  await click('Atlas')
  for (const [name, value] of Object.entries({ jobRole: 'Intern', batchYear: '2027', driveType: 'INTERNSHIP',
    deadline: localTime(deadline), minCgpa: '6' })) {
    fireEvent.change(document.querySelector('[role=dialog] [name=' + name + ']')!, { target: { value } })
  }
  await click('Save draft')
  await screen.findByText('Choose at least one branch.')
  expect(writes).toHaveLength(0)
  await click('CS · Computing')
  await click('Save draft')
  await screen.findByText('Draft created')
  expect(writes).toEqual([['post', '/drives', { jobRole: 'Intern', batchYear: 2027, companyId: 3,
    driveType: 'INTERNSHIP', deadline: new Date(deadline).toISOString(), minCgpa: 6, maxBacklogs: 0,
    branchCodes: ['CS'], apply2nMinus1Rule: false }]])
})
test('updates a draft while preserving deadline and locking assigned company', async () => {
  const writes = mount()
  await click('Manage')
  await click('Edit draft')
  await screen.findByText('CS · Computing')
  expect(screen.queryByText('Change company')).toBeNull()
  fireEvent.change(screen.getByLabelText('Job role'), { target: { value: 'Lead' } })
  await click('Save draft')
  await screen.findByText('Draft updated')
  expect(writes).toEqual([['put', '/drives/2', expect.objectContaining({ jobRole: 'Lead', deadline, ctcLpa: 12 })]])
})
test('keeps assignments outside current recruiter results and uses profile IDs', async () => {
  const writes = mount()
  await click('Manage')
  await click('Manage recruiters')
  await click('hr@example.invalid · #7')
  await click('Save assignments (2)')
  await waitFor(() => expect(writes).toEqual([['put', '/drives/2/recruiters', { recruiterIds: [9, 7] }]]))
})
test.each([
  ['DRAFT', 'Publish drive', 'OPEN'], ['OPEN', 'Close applications', 'CLOSED'],
  ['CLOSED', 'Complete drive', 'COMPLETED'], ['OPEN', 'Cancel drive', 'CANCELLED'],
] as const)('confirms %s → %s', async (status, action, target) => {
  const writes = mount(status)
  await click('Manage')
  await click(action)
  expect(writes).toHaveLength(0)
  await click('Confirm ' + action.toLowerCase())
  await waitFor(() => expect(writes).toEqual([['put', '/drives/2/status', { status: target }]]))
})
test.each(['CANCELLED', 'COMPLETED'] as const)('%s is read only', async status => {
  mount(status)
  await click('Manage')
  await screen.findByText('Check eligibility')
  expect(screen.queryByText(/Manage recruiters|Edit draft|Cancel drive|Publish drive/)).toBeNull()
})
test.each([true, false])('displays server eligibility and every reason (%s)', async eligible => {
  mount('OPEN', eligible)
  await click('Manage')
  await click('Check eligibility')
  await click('A Student · R1')
  await screen.findByText(eligible ? 'Eligible' : 'Ineligible')
  if (!eligible) {
    screen.getByText('Must exceed 13 LPA')
    screen.getByText('Already applied')
  }
})
