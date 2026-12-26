import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { AxiosError } from 'axios'
import { afterEach, expect, test, vi } from 'vitest'
import { api } from '@/api/client'
import { endSession, useSession } from '@/stores/session'
import Rounds from './Rounds'

const original = api.defaults.adapter
const client = new QueryClient()
const date = '2030-01-01T12:30:00Z'
const drive = { id: 8, jobRole: 'Engineer', companyId: 2, companyName: 'Atlas', driveType: 'FULL_TIME',
  batchYear: 2027, minCgpa: 7, maxBacklogs: 0, apply2nMinus1Rule: false, deadline: date,
  acceptingApplications: false, branchCodes: ['CS'], recruiterIds: [] }
const round = { id: 2, driveId: 8, name: 'Test', seqNo: 1, scheduledAt: date, venue: 'Hall', status: 'SCHEDULED' }
const active = { ...round, status: 'IN_PROGRESS' }
const next = { ...round, id: 3, name: 'Interview', seqNo: 2 }

function mount(items = [round], status = 'CLOSED', pending = 1) {
  const calls: unknown[] = []
  const responses: Record<string, unknown> = {
    '/drives/8': { ...drive, status }, '/drives/8/rounds': items,
    '/drives/8/applications/stats': { driveId: 8, totalApplications: 2, nonWithdrawnApplications: 2,
      applied: 2, withdrawn: 0, shortlisted: 0, selected: 0, rejected: 0 },
    '/rounds/2/stats': { totalCandidates: 2, pending, passed: 2 - pending, failed: 0, absent: 0,
      readyForPublication: !pending, status: items[0]?.status },
    '/rounds/2/candidates': [{ applicationId: 41, fullName: 'Student One', rollNo: 'R1' },
      { applicationId: 42, fullName: 'Student Two', rollNo: 'R2' }],
    '/rounds/2/results': [{ applicationId: 42, result: 'PASSED' }, { applicationId: 41, result: pending ? null : 'PASSED' }],
    '/rounds/2/results/template': new Blob(['applicationId,result'], { type: 'text/csv' }),
    '/rounds/2/results/export': new Blob(['applicationId,result'], { type: 'text/csv' }),
  }
  useSession.setState({ session: { token: crypto.randomUUID(), expiresAt: Date.now() + 900000,
    account: { id: 1, role: 'TPO_ADMIN', email: 'admin@example.invalid', active: true, profileConfigured: true } } })
  api.defaults.adapter = async config => {
    if (config.data instanceof FormData) {
      const file = config.data.get('file') as File
      calls.push([config.url, file.name])
      const response = { config, status: 200, statusText: '', headers: {}, data: { processed: 2, changed: 1 } }
      if (file.name === 'bad.csv') throw new AxiosError('Invalid', undefined, config, undefined, {
        ...response, status: 400, data: { detail: 'No results saved.', errors: [{ row: 2, field: 'result', message: 'Invalid result' }] },
      })
      return response
    }
    if (config.method !== 'get') calls.push([config.method, config.url, config.data && JSON.parse(config.data)])
    return { config, data: responses[config.url!], status: 200, statusText: '', headers: {} }
  }
  render(<MemoryRouter initialEntries={['/admin/rounds?driveId=8']}>
    <QueryClientProvider client={client}><Rounds /></QueryClientProvider>
  </MemoryRouter>)
  return calls
}
afterEach(() => {
  cleanup()
  client.clear()
  endSession()
  api.defaults.adapter = original
  vi.restoreAllMocks()
})
async function click(label: string) {
  fireEvent.click(await screen.findByText(label))
}
test('creates a scheduled round with an absolute time', async () => {
  const calls = mount([])
  await click('Add round')
  for (const [name, value] of Object.entries({ name: 'Test', scheduledAt: '2030-02-01T12:00', venue: 'Lab' })) {
    fireEvent.change(document.querySelector('[name=' + name + ']')!, { target: { value } })
  }
  await click('Save round')
  await screen.findByText('Round scheduled')
  expect(calls).toEqual([['post', '/drives/8/rounds', { name: 'Test', seqNo: 1, venue: 'Lab',
    scheduledAt: new Date('2030-02-01T12:00').toISOString(), instructions: null }]])
})
test('updates without changing the timestamp', async () => {
  const calls = mount()
  await click('Edit')
  fireEvent.change(screen.getByLabelText('Round name'), { target: { value: 'Aptitude' } })
  await click('Save round')
  await screen.findByText('Round updated')
  expect(calls).toEqual([['put', '/rounds/2', expect.objectContaining({ name: 'Aptitude', scheduledAt: date })]])
})
test('requires confirmation before deleting', async () => {
  const calls = mount()
  await click('Delete')
  expect(calls).toHaveLength(0)
  await click('Confirm delete')
  await screen.findByText('Round deleted')
  expect(calls).toEqual([['delete', '/rounds/2', undefined]])
})
test('only starts the earliest scheduled round', async () => {
  const calls = mount([round, next])
  await click('Start round')
  await screen.findByText(/Applied applicants: 2/)
  await click('Confirm start')
  await screen.findByText('Round started')
  expect(calls).toEqual([['put', '/rounds/2/start', undefined]])
})
test('requires closed applications to start', async () => {
  mount([round], 'OPEN')
  await screen.findByText('1. Test')
  expect(screen.queryByText('Start round')).toBeNull()
})
test('locks the plan and joins results by application ID while publication is blocked', async () => {
  const calls = mount([active, next])
  await click('Manage results')
  expect(screen.queryByText('Add round')).toBeNull()
  expect(screen.queryByText('Start round')).toBeNull()
  expect((await screen.findByText('Publish results') as HTMLButtonElement).disabled).toBe(true)
  await click('Record result')
  fireEvent.change(screen.getByLabelText('Result'), { target: { value: 'ABSENT' } })
  await click('Save result')
  await screen.findByText('Result saved')
  expect(calls).toEqual([['put', '/rounds/2/results/41', { result: 'ABSENT' }]])
})
test.each([true, false])('explains the consequences before publishing, final=%s', async final => {
  const calls = mount(final ? [active] : [active, next], 'CLOSED', 0)
  await click('Manage results')
  await click('Publish results')
  await screen.findByText(final ? /selected for this drive/ : /shortlisted for the next round/)
  expect(calls).toHaveLength(0)
  await click('Confirm publication')
  await screen.findByText('Results published')
  expect(calls).toEqual([['put', '/rounds/2/publish', undefined]])
})
test('shows CSV errors by row and accepts a corrected file', async () => {
  const calls = mount([active])
  await click('Manage results')
  await click('Import CSV')
  const input = screen.getByLabelText('Results CSV')
  for (const name of ['bad.csv', 'good.csv']) {
    const value = name === 'bad.csv' ? 'INVALID' : 'PASSED'
    const file = new File(['applicationId,result\n41,' + value + '\n42,PASSED'], name, { type: 'text/csv' })
    fireEvent.change(input, { target: { files: [file] } })
    // jsdom's native required-file check ignores the mocked FileList.
    fireEvent.submit(input.closest('form')!)
    await screen.findByText(name === 'bad.csv' ? /Row 2 · result · Invalid result/ : '2 processed · 1 changed')
  }
  expect(calls).toEqual([['/rounds/2/results/import', 'bad.csv'], ['/rounds/2/results/import', 'good.csv']])
})
test('published results remain read only', async () => {
  mount([{ ...round, status: 'COMPLETED' }], 'COMPLETED', 0)
  await click('View results')
  await screen.findByText('Student One')
  expect(screen.queryByText('Import CSV')).toBeNull()
  expect(screen.queryByText('Publish results')).toBeNull()
  expect(screen.queryByText('Edit result')).toBeNull()
})
test.each(['Download template', 'Export results'])('downloads CSV using %s', async label => {
  mount([active])
  const anchor = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => {})
  vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:csv')
  await click('Manage results')
  await click(label)
  await waitFor(() => expect(anchor).toHaveBeenCalledOnce())
})
