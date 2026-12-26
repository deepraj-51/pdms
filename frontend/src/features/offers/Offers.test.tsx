import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { afterEach, expect, test, vi } from 'vitest'
import { api } from '@/api/client'
import { endSession, useSession } from '@/stores/session'
import Offers from './Offers'

const adapter = api.defaults.adapter
const client = new QueryClient()
const date = '2099-01-01T12:00:00Z'
const drive = { id: 2, companyId: 3, companyName: 'Atlas', jobRole: 'Engineer', driveType: 'FULL_TIME',
  batchYear: 2027, minCgpa: 7, maxBacklogs: 0, ctcLpa: 12, apply2nMinus1Rule: true,
  branchCodes: ['CS'], recruiterIds: [], acceptingApplications: false, deadline: date, status: 'CLOSED' }
const person = { applicationId: 41, studentId: 4, rollNo: 'T17', driveId: 2, fullName: 'Candidate',
  email: 'test@example.invalid', branchCode: 'CS', batchYear: 2027, cgpa: 8, backlogs: 0, status: 'SELECTED', appliedAt: date }
const offer = { id: 6, applicationId: 42, driveId: 2, fullName: 'Other', rollNo: 'T170', companyName: 'Atlas',
  jobRole: 'Engineer', offerType: 'FULL_TIME', ctcLpa: 12, status: 'OFFERED', responseDeadline: date, offeredAt: date }
const stats = { totalOffers: 1, accepted: 0, declined: 0, pending: 1, expired: 0,
  uniqueStudentsWithOffers: 1, uniqueStudentsWithAcceptedOffers: 0, highestCtcLpa: 12, averageCtcLpa: 12 }
const page = (item: unknown) => ({ content: [item], page: 0, size: 10, totalElements: 1 })
const path = '/drives/2/offers'
function mount(overrides: Record<string, unknown> = {}, url = '/admin/offers?driveId=2') {
  const calls: { path: string; method: string; params: unknown; body: unknown }[] = []
  const responses: Record<string, unknown> = {
    '/drives': page(drive), '/drives/2': drive, '/drives/2/applications': page(person),
    '/offers': page(offer), '/offers/6': offer, '/offers/stats': stats, [path]: page(offer), [path + '/stats']: stats,
    '/applications/41/offer': offer, '/offers/6/deadline': offer, '/offers/export': new Blob(['OfferId'], { type: 'text/csv' }),
    ...overrides,
  }
  useSession.setState({ session: { token: crypto.randomUUID(), expiresAt: Date.now() + 900000,
    account: { id: 1, role: 'TPO_ADMIN', email: 'admin@example.invalid', active: true, profileConfigured: true } } })
  api.defaults.adapter = async config => {
    calls.push({ path: config.url!, method: config.method!, params: config.params, body: config.data && JSON.parse(config.data) })
    return { config, data: responses[config.url!], status: 200, statusText: '', headers: {} }
  }
  render(<MemoryRouter initialEntries={[url]}><QueryClientProvider client={client}><Offers /></QueryClientProvider></MemoryRouter>)
  return calls
}
afterEach(() => {
  cleanup()
  client.clear()
  endSession()
  api.defaults.adapter = adapter
  vi.restoreAllMocks()
})
async function click(text: string) {
  fireEvent.click(await screen.findByText(text))
}
async function pick() {
  await click('Issue offer')
  await click('Candidate · T17')
}
function change(name: string, value: string) {
  fireEvent.change(document.querySelector('[role=dialog] [name=' + name + ']')!, { target: { value } })
}
test('switches between global totals and a single drive', async () => {
  mount({}, '/admin/offers')
  await screen.findByText(/All drives · 1/)
  await click('Choose drive')
  await click('View offers')
  await screen.findByText(/Drive totals · 1/)
  await click('← All offers')
  await screen.findByText(/All drives · 1/)
})
test.each(['FULL_TIME', 'INTERNSHIP', 'INTERN_PLUS_FTE'])('reviews %s terms before issuing against a selected application', async type => {
  const calls = mount({ '/drives/2': { ...drive, driveType: type } })
  await pick()
  await screen.findByText('Review offer')
  expect(calls).toContainEqual(expect.objectContaining({ path: '/drives/2/applications', params: expect.objectContaining({ status: 'SELECTED' }) }))
  expect(!!screen.queryByLabelText('CTC (LPA)')).toBe(type !== 'INTERNSHIP')
  expect(!!screen.queryByLabelText(/Monthly stipend/)).toBe(type !== 'FULL_TIME')
  if (type !== 'FULL_TIME') change('monthlyStipend', '20000')
  change('deadline', '2098-01-01T10:00')
  change('joiningDate', '2098-03-01')
  await click('Review offer')
  expect(calls.some(call => call.method === 'post')).toBe(false)
  await click('Confirm issue')
  await screen.findByText('Offer #6 issued')
  expect(calls).toContainEqual(expect.objectContaining({ method: 'post', path: '/applications/41/offer', body: {
    responseDeadline: new Date('2098-01-01T10:00').toISOString(), joiningDate: '2098-03-01',
    ...(type !== 'INTERNSHIP' && { ctcLpa: 12 }), ...(type !== 'FULL_TIME' && { monthlyStipend: 20000 }),
  } }))
})
test('blocks duplicate offers by exact application ID', async () => {
  mount({ [path]: page({ ...offer, applicationId: 41 }) })
  await pick()
  await screen.findByText(/already issued/)
  expect(screen.queryByText('Review offer')).toBeNull()
})
test('hides issuance on open drives', async () => {
  mount({ '/drives/2': { ...drive, status: 'OPEN' } })
  await screen.findByText('Details')
  expect(screen.queryByText('Issue offer')).toBeNull()
})
test('rejects a past deadline', async () => {
  mount()
  await pick()
  await screen.findByText('Review offer')
  change('deadline', '2000-01-01T12:00')
  await click('Review offer')
  await screen.findByText(/Choose a future/)
})
test('extends the offer by ID only for a later deadline', async () => {
  const calls = mount()
  await click('Details')
  await screen.findByText('Extend deadline')
  change('deadline', '2098-01-01T12:00')
  await click('Extend deadline')
  await screen.findByText(/Choose a deadline later/)
  expect(calls.some(call => call.method === 'put')).toBe(false)
  change('deadline', '2099-03-01T12:00')
  await click('Extend deadline')
  await screen.findByText('Response deadline extended')
  expect(calls).toContainEqual(expect.objectContaining({ path: '/offers/6/deadline', method: 'put',
    body: { responseDeadline: new Date('2099-03-01T12:00').toISOString() } }))
})
test.each(['ACCEPTED', 'DECLINED', 'EXPIRED'])('%s offers are read only', async status => {
  mount({ '/offers/6': { ...offer, status } })
  await click('Details')
  const dialog = within(screen.getByRole('dialog'))
  await dialog.findByText('Respond by')
  expect(dialog.queryByText('Extend deadline')).toBeNull()
})
test('CSV uses the selected drive and applied filters across pages', async () => {
  const calls = mount()
  vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:csv')
  const download = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => {})
  await screen.findByText('Export CSV')
  fireEvent.change(screen.getByLabelText('Offer status'), { target: { value: 'ACCEPTED' } })
  await click('Apply')
  await click('Export CSV')
  await waitFor(() => expect(download).toHaveBeenCalledOnce())
  expect(calls).toContainEqual(expect.objectContaining({ path: '/offers/export',
    params: { status: 'ACCEPTED', driveId: 2, sortBy: 'offeredAt', direction: 'asc' } }))
})
