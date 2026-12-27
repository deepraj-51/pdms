import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { afterEach, expect, test, vi } from 'vitest'
import { AxiosError } from 'axios'
import { api } from '@/api/client'
import { endSession, useSession } from '@/stores/session'
import Reports from './Reports'
import { root } from './data'

const original = api.defaults.adapter
const client = new QueryClient()
const group = { students: 4, placed: 1, unplaced: 3, placementPercentage: 25, averageCtcLpa: 12 }
const performance = { companyName: 'Atlas', applications: 4, selected: 2, offers: 2, accepted: 1,
  selectionRate: 50, acceptanceRate: 50 }
const student = { studentId: 5, fullName: 'Student One', rollNo: 'R5', branchCode: 'CS', batchYear: 2027,
  cgpa: 8, applications: 2, offers: 1, companyName: 'Atlas', ctcLpa: 12 }
const roster = { page: 0, size: 10, totalElements: 12, content: [student] }
const placed = '/reports/students/placed'
const unplaced = '/reports/students/unplaced'

function mount(overrides: Record<string, unknown> = {}) {
  const calls: { path: string; params: unknown }[] = []
  const responses: Record<string, unknown> = {
    [root + 'trends']: [{ ...group, batchYear: 2027 }],
    [root + 'branches']: [
      { ...group, branchCode: 'CS', branchName: 'Computing' },
      { ...group, branchCode: 'IT', branchName: 'Technology', students: 6, placed: 3, unplaced: 3, placementPercentage: 50 },
    ],
    [root + 'monthly']: [{ month: '2026-06', applications: 7, drivesPublished: 3, offersIssued: 2, accepted: 1, declined: 0 }],
    [root + 'companies']: [{ ...performance, companyId: 9, drives: 1, uniqueStudentsRecruited: 1, highestOfferedCtcLpa: 14 }],
    [root + 'drives']: [{ ...performance, driveId: 2, jobRole: 'Analyst', status: 'COMPLETED', participated: 3, shortlisted: 2 }],
    [root + 'funnel']: { ...performance, participated: 3, shortlisted: 2, applicationToSelection: 50, selectionToOffer: 100,
      offerToAcceptance: 50, applicationToAcceptance: 25 },
    [root + 'packages']: { summary: { highestCtcLpa: 12, lowestCtcLpa: 12, medianCtcLpa: 12, averageCtcLpa: 12,
      acceptedStipends: 1, averageMonthlyStipend: 30000, highestMonthlyStipend: 30000 },
      distribution: [{ rangeLpa: '[10,15)', students: 1 }] },
    [placed]: roster, [unplaced]: { ...roster, content: [{ ...student, fullName: 'Student Two', companyName: null, ctcLpa: null }] },
    ...overrides,
  }
  useSession.setState({ session: { account: { id: 1, email: 'admin@example.invalid', role: 'TPO_ADMIN', active: true, profileConfigured: true },
    token: crypto.randomUUID(), expiresAt: Date.now() + 900000 } })
  api.defaults.adapter = async config => {
    const path = config.url!
    calls.push({ path, params: config.params })
    const data = path.endsWith('/export') ? new Blob(['test'], { type: 'text/csv' }) : responses[path]
    const response = { config, status: 200, data, statusText: '', headers: {} }
    if (data === 403) throw new AxiosError('Forbidden', undefined, config, undefined, { ...response, status: 403 })
    return response
  }
  render(<QueryClientProvider client={client}><Reports /></QueryClientProvider>)
  return calls
}

afterEach(() => {
  cleanup()
  client.clear()
  endSession()
  api.defaults.adapter = original
  vi.restoreAllMocks()
})

async function click(name: string) {
  fireEvent.click(await screen.findByRole('button', { name }))
}
function select(name: string, value: string) {
  fireEvent.change(screen.getByLabelText(name), { target: { value } })
}

test('computes the rate from combined student counts rather than averaging branch rates', async () => {
  mount()
  await screen.findByText('40%')
  await click('Rate')
  screen.getByText('Share of students placed in each branch')
})
test('keeps batch and branch filters across reports and clears both', async () => {
  const calls = mount()
  await screen.findByRole('option', { name: '2027' })
  await screen.findByRole('option', { name: 'CS · Computing' })
  select('Batch year', '2027')
  select('Branch', 'CS')
  await click('Batch trends')
  await screen.findByText('Placement rate by batch')
  expect(calls).toContainEqual({ path: root + 'trends', params: { batchYear: 2027, branchCode: 'CS' } })
  await click('Clear filters')
  expect((screen.getByLabelText('Branch') as HTMLSelectElement).value).toBe('')
  expect((screen.getByLabelText('Batch year') as HTMLSelectElement).value).toBe('')
})
test('distinguishes a missing cohort from zero placement', async () => {
  mount({ [root + 'branches']: [] })
  await screen.findByText('No matching records')
  screen.getByText('—')
})
test('switches monthly measures while keeping the exact totals', async () => {
  mount()
  await click('Monthly')
  await screen.findByText('Monthly activity')
  select('Monthly metric', 'accepted')
  expect(within(screen.getByRole('list')).getByText('1')).toBeTruthy()
  within(screen.getByRole('table')).getByText('7')
})
test('displays conversion percentages from the backend', async () => {
  mount()
  await click('Funnel')
  await screen.findByText('100%')
  screen.getByText('25%')
})
test('uses distinct units for salary bands and monthly stipends', async () => {
  mount()
  await click('Packages')
  await screen.findByText('10 to <15')
  expect(screen.getAllByText('₹30,000')).toHaveLength(2)
  expect(screen.getAllByText('12 LPA')).toHaveLength(4)
})
test.each(['Branches', 'Companies', 'Drives', 'Packages'])('%s CSV uses the active branch', async section => {
  const calls = mount()
  const download = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => {})
  vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:test')
  await screen.findByRole('option', { name: 'CS · Computing' })
  select('Branch', 'CS')
  await click(section)
  await click('Export CSV')
  await waitFor(() => expect(download).toHaveBeenCalledOnce())
  expect(calls).toContainEqual({ path: root + section.toLowerCase() + '/export', params: { branchCode: 'CS' } })
})
test.each(['Placed', 'Unplaced'])('%s export retains search and sorting across pages', async groupName => {
  const calls = mount()
  const download = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => {})
  vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:test')
  await click('Students')
  await click(groupName)
  select('Name or roll number', ' R5 ')
  select('Sort by', 'cgpa')
  select('Direction', 'desc')
  await click('Apply')
  await click('Next page')
  await click('Export CSV')
  await waitFor(() => expect(download).toHaveBeenCalledOnce())
  const path = groupName === 'Placed' ? placed : unplaced
  expect(calls).toContainEqual({ path, params: expect.objectContaining({ page: 1 }) })
  expect(calls).toContainEqual({ path: path + '/export', params: { search: 'R5', sortBy: 'cgpa', direction: 'desc' } })
})
test('resets the student list when switching groups', async () => {
  mount()
  await click('Students')
  await screen.findByText('Student One')
  select('Name or roll number', 'R5')
  await click('Unplaced')
  await screen.findByText('Student Two')
  expect((screen.getByLabelText('Name or roll number') as HTMLInputElement).value).toBe('')
  expect(screen.queryByText('Accepted CTC')).toBeNull()
})
test('does not offer a download when access is denied', async () => {
  mount({ [root + 'companies']: 403 })
  await click('Companies')
  await screen.findByText(/Access denied/)
  expect(screen.queryByText('Export CSV')).toBeNull()
})
