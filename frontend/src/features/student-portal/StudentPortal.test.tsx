import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { cleanup, fireEvent, render, screen, within } from '@testing-library/react'
import { AxiosError } from 'axios'
import { MemoryRouter } from 'react-router'
import { afterEach, expect, test } from 'vitest'
import { api } from '@/api/client'
import { endSession, useSession } from '@/stores/session'
import Applications from './Applications'
import Dashboard from './Dashboard'
import Drives from './Drives'
import Offers from './Offers'
import Profile from './Profile'
import Rounds from './Rounds'

const adapter = api.defaults.adapter
const date = '2099-01-01T10:00:00Z'
const role = { companyName: 'Atlas', jobRole: 'Engineer', driveId: 8, ctcLpa: 12 }
const drive = { ...role, driveType: 'FULL_TIME', eligible: true, reasons: [], deadline: date }
const application = { ...role, id: 17, status: 'APPLIED', appliedAt: date }
const offer = { ...role, id: 4, rollNo: 'R1', fullName: 'Applicant', applicationId: 17, offerType: 'FULL_TIME',
  status: 'OFFERED', offeredAt: date, responseDeadline: date }
const profile = { id: 5, fullName: 'Applicant', rollNo: 'R1', branchCode: 'CS', branchName: 'Computing',
  batchYear: 2027, cgpa: 8, backlogs: 0, verified: false }
const eligibility = '/students/me/drives/8/eligibility'
const mine = '/students/me'
const page = (row: unknown) => ({ content: [row], page: 0, size: 10, totalElements: 1 })
const client = new QueryClient()

function mount(view: React.ReactNode, overrides: Record<string, unknown> = {}, url = '/') {
  const writes: unknown[] = []
  const responses: Record<string, unknown> = {
    [mine]: profile, [mine + '/drives']: page(drive), [eligibility]: drive,
    [mine + '/applications']: page(application), [mine + '/applications/17']: application,
    [mine + '/offers']: page(offer), [mine + '/offers/4']: offer,
    [mine + '/placement-summary']: { totalOffers: 1, acceptedOffers: 0, declinedOffers: 0, pendingOffers: 1,
      expiredOffers: 0, hasAcceptedFullTimeOffer: false, placementPolicyThresholdLpa: 23 },
    '/dashboard/student': { profile, opportunities: { openDrives: 1, eligibleDrives: 1 },
      applications: { total: 1, applied: 1, shortlisted: 0, selected: 0, rejected: 0, withdrawn: 0 },
      offers: { total: 1, pending: 1, accepted: 0 }, placement: { placed: false }, upcomingDeadlines: [drive],
      participatingRounds: [], pendingOffers: [{ offerId: 4, companyName: 'Atlas', responseDeadline: date }],
      recentApplications: [{ applicationId: 17, jobRole: 'Engineer', status: 'APPLIED', updatedAt: date }] },
    ...overrides,
  }
  useSession.setState({ session: { token: crypto.randomUUID(), expiresAt: Date.now() + 900000,
    account: { id: 3, email: 'student@example.invalid', role: 'STUDENT', active: true, profileConfigured: true } } })
  api.defaults.adapter = async config => {
    if (config.method !== 'get') writes.push([config.method, config.url, config.data && JSON.parse(config.data)])
    const data = responses[config.url!]
    const response = { config, data, status: 200, statusText: '', headers: {} }
    if (data === 409) throw new AxiosError('Conflict', undefined, config, undefined, {
      ...response, status: 409, data: { detail: 'Ineligible', reasons: [{ code: 'DEADLINE_PASSED', message: 'Window closed' }] },
    })
    return response
  }
  render(<MemoryRouter initialEntries={[url]}><QueryClientProvider client={client}>{view}</QueryClientProvider></MemoryRouter>)
  return writes
}

afterEach(() => {
  cleanup()
  client.clear()
  endSession()
  api.defaults.adapter = adapter
})

async function click(label: string) {
  fireEvent.click(await screen.findByText(label))
}

test('dashboard links to personal application, offer and drive records', async () => {
  mount(<Dashboard />)
  await screen.findByText('Eligible drives')
  for (const target of ['offers?id=4', 'applications?id=17', 'drives?id=8']) {
    expect(document.querySelector('a[href="/student/' + target + '"]')).toBeTruthy()
  }
})
test('shows the read-only student profile with verification status', async () => {
  mount(<Profile />)
  await screen.findByText('Verification pending')
  screen.getByText('R1')
  expect(screen.queryByRole('textbox')).toBeNull()
})
test('cards and list show the same opportunity without starting an application', async () => {
  const writes = mount(<Drives />)
  await screen.findByRole('article')
  await click('List')
  expect(screen.getByRole('table', { name: 'Drives' })).toBeTruthy()
  await click('Cards')
  expect(screen.getByRole('article')).toBeTruthy()
  expect(writes).toHaveLength(0)
})

test('submits an application only after confirmation', async () => {
  const writes = mount(<Drives />)
  await click('Review drive')
  await click('Apply for drive')
  expect(writes).toHaveLength(0)
  await click('Confirm apply for drive')
  await screen.findByText('Application submitted')
  expect(writes).toEqual([['post', '/drives/8/applications', undefined]])
})
test('displays all failure reasons from the current eligibility check', async () => {
  mount(<Drives />, { [eligibility]: { ...drive, eligible: false, reasons: [
    { code: 'BATCH_MISMATCH', message: 'Batch mismatch' }, { code: 'STUDENT_NOT_VERIFIED', message: 'Unverified' },
  ] } })
  await click('Review drive')
  await screen.findByText('Batch mismatch')
  screen.getByText('Unverified')
  expect(screen.queryByText('Apply for drive')).toBeNull()
})
test('reports an eligibility change during submission', async () => {
  mount(<Drives />, { '/drives/8/applications': 409 }, '/?id=8')
  await click('Apply for drive')
  await click('Confirm apply for drive')
  await screen.findByText('Window closed')
})
test('withdraws by application ID despite the already applied reason', async () => {
  const writes = mount(<Applications />, { [eligibility]: { ...drive, eligible: false,
    reasons: [{ code: 'ALREADY_APPLIED', message: 'Already applied' }] } })
  await click('Details')
  await click('Withdraw')
  await click('Confirm withdraw')
  await screen.findByText('Application withdrawn')
  expect(writes).toEqual([['put', '/applications/17/withdraw', undefined]])
})
test('blocks withdrawal on a closed drive', async () => {
  mount(<Applications />, { [eligibility]: { ...drive, eligible: false,
    reasons: [{ code: 'DRIVE_NOT_OPEN', message: 'Closed' }] } })
  await click('Details')
  await screen.findByText('The withdrawal window is closed.')
  expect(screen.queryByText('Withdraw')).toBeNull()
})
test('links withdrawn applications to a fresh eligibility check', async () => {
  mount(<Applications />, { [mine + '/applications/17']: { ...application, status: 'WITHDRAWN' } })
  await click('Details')
  const link = await screen.findByText(/Check eligibility to reapply/)
  expect(link.getAttribute('href')).toBe('/student/drives?id=8')
})
test('only reveals published results', async () => {
  const round = { id: 1, driveId: 8, name: 'Test', seqNo: 1, scheduledAt: date, venue: 'Hall' }
  mount(<Rounds />, { [mine + '/applications/17/rounds']: [
    { round: { ...round, status: 'COMPLETED' }, result: 'PASSED' },
    { round: { ...round, id: 2, status: 'IN_PROGRESS' }, result: 'FAILED' },
  ] })
  await click('View rounds')
  await screen.findByText('PASSED')
  screen.getByText('Awaiting publication')
  expect(screen.queryByText('FAILED')).toBeNull()
})
test('accepts a personal offer after confirmation and shows policy threshold', async () => {
  const writes = mount(<Offers />)
  await screen.findByText(/must exceed 23 LPA/)
  await click('View offer')
  await click('Accept offer')
  expect(writes).toHaveLength(0)
  await click('Confirm acceptance')
  await screen.findByText('Offer accepted')
  expect(writes).toEqual([['put', mine + '/offers/4/accept', undefined]])
})
test('declines with an optional reason', async () => {
  const writes = mount(<Offers />)
  await click('View offer')
  await click('Decline offer')
  fireEvent.change(screen.getByLabelText('Reason (optional)'), { target: { value: ' Further study ' } })
  await click('Confirm decline')
  await screen.findByText('Offer declined')
  expect(writes).toEqual([['put', mine + '/offers/4/decline', { declineReason: 'Further study' }]])
})
test.each(['EXPIRED', 'ACCEPTED', 'DECLINED'])('%s offers cannot be changed', async status => {
  mount(<Offers />, { [mine + '/offers/4']: { ...offer, status } })
  await click('View offer')
  const dialog = within(screen.getByRole('dialog'))
  await dialog.findByText('Respond by')
  expect(dialog.queryByText('Accept offer')).toBeNull()
  expect(dialog.queryByText('Decline offer')).toBeNull()
})
