import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { afterEach, expect, test, vi } from 'vitest'
import { api } from '@/api/client'
import { endSession, useSession } from '@/stores/session'
import Applications from './Applications'

const original = api.defaults.adapter
const date = '2026-05-01T00:00:00Z'
const drive = { id: 8, jobRole: 'Analyst', companyId: 2, companyName: 'Atlas', driveType: 'FULL_TIME',
  status: 'OPEN', batchYear: 2027, minCgpa: 7, maxBacklogs: 0, apply2nMinus1Rule: false,
  deadline: date, acceptingApplications: false, branchCodes: ['CS'], recruiterIds: [] }
const row = { applicationId: 41, studentId: 12, driveId: 8, fullName: 'Test Candidate', rollNo: 'T17',
  email: 'candidate@example.invalid', branchCode: 'CS', batchYear: 2027, cgpa: 8, backlogs: 0,
  appliedAt: date, withdrawnAt: date, status: 'WITHDRAWN' }
const page = (item: unknown) => ({ page: 0, size: 10, totalElements: 1, content: [item] })
const path = '/drives/8/applications'
const client = new QueryClient()
function mount(url = '/admin/applications?driveId=8', overrides: Record<string, unknown> = {}) {
  const calls: { path: string; params: unknown }[] = []
  useSession.setState({ session: { token: crypto.randomUUID(), expiresAt: Date.now() + 900000,
    account: { id: 1, role: 'TPO_ADMIN', email: 'admin@example.invalid', active: true, profileConfigured: true } } })
  const responses: Record<string, unknown> = {
    '/drives': page(drive), '/drives/8': drive, [path]: page(row), '/applications/41': row,
    [path + '/stats']: { driveId: 8, totalApplications: 25, applied: 24, withdrawn: 1,
      shortlisted: 0, rejected: 0, selected: 0, nonWithdrawnApplications: 24 },
    [path + '/export']: new Blob(['RollNo'], { type: 'text/csv;charset=UTF-8' }), ...overrides,
  }
  api.defaults.adapter = async config => {
    calls.push({ path: config.url!, params: config.params })
    return { config, status: 200, statusText: '', headers: {}, data: responses[config.url!] }
  }
  render(<MemoryRouter initialEntries={[url]}><QueryClientProvider client={client}><Applications /></QueryClientProvider></MemoryRouter>)
  return calls
}

afterEach(() => {
  cleanup()
  client.clear()
  endSession()
  api.defaults.adapter = original
  vi.restoreAllMocks()
})

test('chooses a drive before loading applicant information and can return to the picker', async () => {
  const calls = mount('/admin/applications')
  const choose = await screen.findByText('View applicants')
  expect(calls.map(call => call.path)).toEqual(['/drives'])
  fireEvent.click(choose)
  await screen.findByText(row.fullName)
  fireEvent.click(screen.getByText('Change drive'))
  await screen.findByText('View applicants')
  expect(screen.queryByText(row.fullName)).toBeNull()
})

test('uses the application ID for details and shows withdrawal time', async () => {
  const calls = mount()
  fireEvent.click(await screen.findByText('Details'))
  const detail = within(screen.getByRole('dialog'))
  await detail.findByText(row.email)
  expect(detail.getAllByText('Withdrawn')).toHaveLength(2)
  expect(calls.some(call => call.path === '/applications/41')).toBe(true)
})

test('filters the list and exports all matching pages without changing drive totals', async () => {
  const calls = mount()
  const click = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => {})
  const create = vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:test')
  await screen.findByText(row.fullName)
  screen.getByText(/withdrawals are excluded/i)
  fireEvent.change(screen.getByLabelText('Application status'), { target: { value: 'WITHDRAWN' } })
  fireEvent.change(screen.getByLabelText('Branch code'), { target: { value: 'CS' } })
  fireEvent.change(screen.getByLabelText('Name, roll number or email'), { target: { value: ' T17 ' } })
  fireEvent.change(screen.getByLabelText('Sort by'), { target: { value: 'cgpa' } })
  fireEvent.click(screen.getByText('Apply'))
  fireEvent.click(await screen.findByText('Export CSV'))
  await waitFor(() => expect(click).toHaveBeenCalledOnce())
  expect(create).toHaveBeenCalledOnce()
  const filters = { status: 'WITHDRAWN', search: 'T17', branchCode: 'CS', sortBy: 'cgpa', direction: 'asc' }
  expect(calls).toContainEqual({ path, params: { ...filters, page: 0, size: '10' } })
  expect(calls).toContainEqual({ path: path + '/export', params: filters })
  expect(calls.filter(call => call.path.endsWith('/stats'))).toHaveLength(1)
  screen.getByText('25')
})

test('rejects an unexpected export response', async () => {
  mount(undefined, { [path + '/export']: new Blob(['{}'], { type: 'application/json' }) })
  const click = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => {})
  fireEvent.click(await screen.findByText('Export CSV'))
  await screen.findByRole('alert')
  expect(click).not.toHaveBeenCalled()
})

test('requests the next page for the selected drive', async () => {
  const calls = mount(undefined, { [path]: { ...page(row), totalElements: 11 } })
  fireEvent.click(await screen.findByLabelText('Next page'))
  await waitFor(() => expect(calls).toContainEqual({ path, params: expect.objectContaining({ page: 1, size: 10 }) }))
})

test('supports an empty drive', async () => {
  mount(undefined, { [path]: { ...page(row), totalElements: 0, content: [] } })
  await screen.findByText('No matching applicants')
})
