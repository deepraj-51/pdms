import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { afterEach, expect, test, vi } from 'vitest'
import { api } from '@/api/client'
import { endSession, useSession } from '@/stores/session'
import Dashboard from './Dashboard'
import Company from './Company'
import Drives from './Drives'
import Applicants from './Applicants'
import Rounds from './Rounds'
import Offers from './Offers'

const adapter = api.defaults.adapter
const client = new QueryClient()
const date = '2030-01-01T10:00:00Z'
const drive = { driveId: 9, jobRole: 'Engineer', status: 'CLOSED', applicants: 4, selected: 1, offers: 1, accepted: 0 }
const round = { id: 7, driveId: 9, name: 'Interview', seqNo: 1, scheduledAt: date, venue: 'Hall', status: 'IN_PROGRESS' }
const dashboard = {
  companyName: 'Atlas', assignedDrives: 2, activeDrives: 0, totalApplicants: 4, shortlisted: 1, selected: 1,
  offersIssued: 1, offersAccepted: 0, acceptanceRate: 0, pendingRoundResults: 1,
  drives: [drive, { ...drive, driveId: 10, jobRole: 'Analyst', status: 'COMPLETED' }],
  activeRounds: [{ roundId: 7, driveId: 9, name: 'Interview', jobRole: 'Engineer', scheduledAt: date }],
}
const candidate = { applicationId: 45, fullName: 'Candidate One', rollNo: 'R1' }
const page = (row: unknown) => ({ content: [row], page: 0, totalElements: 1, size: 10 })
const path = '/drives/9'
function mount(view: React.ReactNode, overrides: Record<string, unknown> = {}, url = '/?driveId=9') {
  const calls: { method: string; path: string; params: unknown; data: unknown }[] = []
  const data: Record<string, unknown> = {
    '/dashboard/recruiter': dashboard,
    '/recruiters/me': { id: 3, userId: 87, email: 'hr@example.invalid', companyId: 4, companyName: 'Atlas',
      designation: 'Campus recruiter', createdAt: date },
    [path + '/applications']: page({ ...candidate, branchCode: 'CS', batchYear: 2027, status: 'APPLIED' }),
    '/drives/10/applications': { ...page(candidate), content: [], totalElements: 0 },
    [path + '/rounds']: [round],
    '/rounds/7/stats': { status: 'IN_PROGRESS', totalCandidates: 1, pending: 1, passed: 0, failed: 0, absent: 0, readyForPublication: false },
    '/rounds/7/candidates': [candidate],
    '/rounds/7/results': [{ applicationId: 45, result: null }],
    '/rounds/7/results/import': { processed: 1, changed: 1 },
    '/rounds/7/results/export': new Blob(['applicationId,result'], { type: 'text/csv' }),
    [path + '/offers']: page({ ...candidate, id: 6, offerType: 'FULL_TIME', ctcLpa: 12, status: 'OFFERED', responseDeadline: date }),
    [path + '/offers/stats']: { totalOffers: 1, pending: 1, accepted: 0, declined: 0, expired: 0,
      uniqueStudentsWithOffers: 1, uniqueStudentsWithAcceptedOffers: 0, highestCtcLpa: 12, averageCtcLpa: 12 },
    ...overrides,
  }
  useSession.setState({ session: { account: { id: 87, email: 'hr@example.invalid', active: true,
    role: 'COMPANY_RECRUITER', profileConfigured: true }, token: crypto.randomUUID(), expiresAt: Date.now() + 900000 } })
  api.defaults.adapter = async config => {
    calls.push({ method: config.method!, path: config.url!, params: config.params,
      data: typeof config.data === 'string' ? JSON.parse(config.data) : config.data })
    return { config, data: data[config.url!], status: 200, statusText: '', headers: {} }
  }
  render(<MemoryRouter initialEntries={[url]}><QueryClientProvider client={client}>{view}</QueryClientProvider></MemoryRouter>)
  return calls
}

afterEach(() => {
  cleanup()
  client.clear()
  endSession()
  api.defaults.adapter = adapter
  vi.restoreAllMocks()
})
async function click(label: string) {
  fireEvent.click(await screen.findByText(label))
}

test('links an active round to its assigned drive', async () => {
  mount(<Dashboard />)
  await screen.findByText('Atlas')
  const link = screen.getByRole('link', { name: /Interview/ })
  expect(link.getAttribute('href')).toBe('/recruiter/rounds?driveId=9&roundId=7')
  screen.getByText('0%')
})
test('uses only the signed-in recruiter profile', async () => {
  const calls = mount(<Company />)
  await screen.findByText('Campus recruiter')
  expect(calls.map(c => c.path)).toEqual(['/recruiters/me'])
  expect(screen.queryByRole('textbox')).toBeNull()
})
test('filters assigned drives locally without calling the admin directory', async () => {
  const calls = mount(<Drives />)
  await screen.findByText('Engineer')
  fireEvent.change(screen.getByLabelText('Drive status'), { target: { value: 'COMPLETED' } })
  await click('Apply')
  screen.getByText('Analyst')
  expect(screen.queryByText('Engineer')).toBeNull()
  expect(calls.map(c => c.path)).toEqual(['/dashboard/recruiter'])
})
test('shows an empty state without assignments', async () => {
  mount(<Applicants />, { '/dashboard/recruiter': { ...dashboard, drives: [], assignedDrives: 0 } })
  await screen.findByText(/No drives assigned/)
})
test.each([Applicants, Rounds, Offers])('rejects an unassigned drive before requesting its records in %s', async Screen => {
  const calls = mount(<Screen />, {}, '/?driveId=55')
  await screen.findByRole('alert')
  expect(calls.map(c => c.path)).toEqual(['/dashboard/recruiter'])
})
test('shows reduced applicant data and clears filters on drive changes', async () => {
  const calls = mount(<Applicants />)
  await screen.findByText('Candidate One')
  expect(screen.queryByText('CGPA')).toBeNull()
  expect(screen.queryByText('Email')).toBeNull()
  fireEvent.change(screen.getByLabelText('Branch code'), { target: { value: 'CS' } })
  await click('Apply')
  await waitFor(() => expect(calls).toContainEqual(expect.objectContaining({ path: path + '/applications',
    params: expect.objectContaining({ branchCode: 'CS' }) })))
  fireEvent.change(screen.getByLabelText('Assigned drive'), { target: { value: '10' } })
  await screen.findByText('No matching applicants')
  expect((screen.getByLabelText('Branch code') as HTMLInputElement).value).toBe('')
  expect(screen.queryByText('Candidate One')).toBeNull()
})
test('records draft results by application ID', async () => {
  const calls = mount(<Rounds />)
  await click('Manage results')
  await click('Record result')
  fireEvent.change(screen.getByLabelText('Result'), { target: { value: 'PASSED' } })
  await click('Save result')
  await screen.findByText('Result saved')
  expect(calls).toContainEqual(expect.objectContaining({ path: '/rounds/7/results/45', method: 'put', data: { result: 'PASSED' } }))
  expect(screen.queryByText('Start round')).toBeNull()
})
test('even complete draft results cannot be published by a recruiter', async () => {
  mount(<Rounds />, {
    '/rounds/7/stats': { status: 'IN_PROGRESS', totalCandidates: 1, pending: 0, passed: 1, failed: 0, absent: 0, readyForPublication: true },
    '/rounds/7/results': [{ applicationId: 45, result: 'PASSED' }],
  }, '/?driveId=9&roundId=7')
  await screen.findByText('Edit result')
  screen.getByText(/office can now publish/)
  expect(screen.queryByText('Publish results')).toBeNull()
})
test('imports results for an active round', async () => {
  const calls = mount(<Rounds />)
  await click('Manage results')
  await click('Import CSV')
  const input = screen.getByLabelText('Results CSV')
  const file = new File(['applicationId,result\n45,PASSED'], 'results.csv', { type: 'text/csv' })
  fireEvent.change(input, { target: { files: [file] } })
  fireEvent.submit(input.closest('form')!)
  await screen.findByText('1 processed · 1 changed')
  expect(calls).toContainEqual(expect.objectContaining({ path: '/rounds/7/results/import', method: 'post', data: expect.any(FormData) }))
})
test('published rounds allow export but no edits', async () => {
  mount(<Rounds />, { [path + '/rounds']: [{ ...round, status: 'COMPLETED' }] })
  const download = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => {})
  vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:test')
  await click('View results')
  await screen.findByText('Read only')
  expect(screen.queryByText('Import CSV')).toBeNull()
  await click('Export results')
  await waitFor(() => expect(download).toHaveBeenCalledOnce())
})
test('offers are limited to the drive and have no admin or decision controls', async () => {
  const calls = mount(<Offers />)
  await screen.findByText('Candidate One')
  await screen.findByText(/Highest CTC/)
  expect(screen.queryByText(/Issue offer|Extend deadline|Accept offer|Decline offer/)).toBeNull()
  expect(calls.map(c => c.path).sort()).toEqual(['/dashboard/recruiter', path + '/offers', path + '/offers/stats'])
})
