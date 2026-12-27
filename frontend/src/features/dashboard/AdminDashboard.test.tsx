import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { afterEach, expect, test } from 'vitest'
import { api } from '@/api/client'
import { endSession, useSession } from '@/stores/session'
import AdminDashboard from './AdminDashboard'
import { MemoryRouter } from 'react-router'

const original = api.defaults.adapter
const dashboard = {
  students: { total: 10, verified: 9, unverified: 1, placed: 2, unplaced: 8, placementPercentage: 20 },
  recruitment: { participatingCompanies: 3, totalDrives: 4, activeDrives: 2, completedDrives: 1 },
  offers: { total: 5, accepted: 3, pending: 1, declined: 0, expired: 1 },
  packages: { highestCtcLpa: 14, averageCtcLpa: 12, medianCtcLpa: 12, lowestCtcLpa: 10,
    acceptedStipends: 0, averageMonthlyStipend: null, highestMonthlyStipend: null },
  upcomingDeadlines: [{ driveId: 1, companyName: 'Campus Labs', jobRole: 'Developer', deadline: '2030-04-20T12:00:00Z' }],
}
const branch = { branchCode: 'CSE', branchName: 'Computer Science', students: 4, placed: 1, unplaced: 3, placementPercentage: 25 }
const funnel = { applications: 21, participated: 13, shortlisted: 10, selected: 5, offers: 5, accepted: 3 }
const client = new QueryClient()

function show(failOnce = '') {
  const requests: { path: string; params: Record<string, unknown>; authorized: boolean }[] = []
  const token = crypto.randomUUID()
  useSession.setState({ session: { token, expiresAt: Date.now() + 900000,
    account: { id: 1, email: 'admin@example.invalid', role: 'TPO_ADMIN', active: true, profileConfigured: true } } })
  api.defaults.adapter = async config => {
    const path = config.url!
    requests.push({ path, params: config.params, authorized: config.headers.Authorization === 'Bearer ' + token })
    if (failOnce && path.endsWith(failOnce)) {
      failOnce = ''
      throw new Error('Unavailable')
    }
    const empty = config.params.batchYear && config.params.branchCode
    const data = path === '/audit-logs' ? { page: 0, size: 4, totalElements: 1, content: [
      { id: 1, action: 'DRIVE_CREATED', entityType: 'DRIVE', entityId: 42, createdAt: '2026-04-01T10:00:00Z' }] }
      : path.endsWith('branches') ? (empty ? [] : [branch])
      : path.endsWith('trends') ? [{ batchYear: 2027 }]
      : path.endsWith('funnel') ? (empty ? { ...funnel, applications: 0 } : funnel)
      : empty ? { ...dashboard,
        students: { total: 0, placed: 0, unplaced: 0, verified: 0, unverified: 0, placementPercentage: 0 },
        offers: { total: 0, accepted: 0, pending: 0, declined: 0, expired: 0 },
        packages: { acceptedStipends: 0, averageCtcLpa: null }, upcomingDeadlines: [] } : dashboard
    return { data, config, status: 200, statusText: 'OK', headers: {} }
  }
  render(<MemoryRouter><QueryClientProvider client={client}><AdminDashboard /></QueryClientProvider></MemoryRouter>)
  return requests
}

afterEach(() => {
  cleanup()
  client.clear()
  api.defaults.adapter = original
  endSession()
})

test('uses authenticated summary, distinct offers, deadlines and application counts', async () => {
  const requests = show()
  expect(screen.getAllByText('Loading placement data').length).toBeGreaterThan(0)
  await screen.findByText('20%')
  expect(screen.getByText('2 placed · 8 unplaced')).toBeTruthy()
  expect(screen.getByText('3 accepted · 1 pending')).toBeTruthy()
  expect(screen.getByText('Campus Labs')).toBeTruthy()
  expect(screen.getByText('₹14 LPA')).toBeTruthy()
  expect(await screen.findByText('21')).toBeTruthy()
  expect(await screen.findByText('drive created · DRIVE #42')).toBeTruthy()
  expect(requests).toHaveLength(5)
  expect(requests.every(r => r.authorized)).toBe(true)
  expect(screen.getByText('1 / 4')).toBeTruthy()
  fireEvent.click(screen.getByRole('button', { name: 'Rate' }))
  expect(screen.getByText('25%')).toBeTruthy()
  const accepted = screen.getByRole('button', { name: /Accepted/ })
  fireEvent.click(accepted)
  expect(accepted.getAttribute('aria-pressed')).toBe('true')
})

test('filters all panels, preserves zero versus missing values and reuses fresh cache', async () => {
  const requests = show()
  await screen.findByText('20%')
  fireEvent.change(screen.getByLabelText('Batch year'), { target: { value: '2027' } })
  await screen.findByText('20%')
  fireEvent.change(screen.getByLabelText('Branch'), { target: { value: 'CSE' } })
  await screen.findByText('No students match this selection.')
  expect(screen.getByText('No offers issued')).toBeTruthy()
  expect(screen.getByText('No upcoming deadlines')).toBeTruthy()
  expect(screen.queryByText('₹14 LPA')).toBeNull()
  expect(screen.queryByText('20%')).toBeNull()
  const scoped = requests.filter(r => r.params.batchYear === 2027 && r.params.branchCode === 'CSE')
  expect(scoped.map(r => r.path).sort()).toEqual(['/dashboard/admin', '/reports/placements/branches', '/reports/placements/funnel'])
  const before = requests.length
  fireEvent.click(screen.getByText('Clear filters'))
  expect(screen.getByText('20%')).toBeTruthy()
  expect(requests).toHaveLength(before)
  fireEvent.click(screen.getByLabelText('Refresh dashboard'))
  await waitFor(() => expect(requests.length).toBe(before + 5))
})

test('retry recovers a failed funnel without hiding the overview', async () => {
  show('funnel')
  const retry = await screen.findByRole('button', { name: 'Retry' })
  expect(screen.getByText('20%')).toBeTruthy()
  fireEvent.click(retry)
  expect(await screen.findByText('21')).toBeTruthy()
})
