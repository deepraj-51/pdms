import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { afterEach, expect, test } from 'vitest'
import { api } from '@/api/client'
import { endSession, useSession } from '@/stores/session'
import Accounts from './Accounts'
import AuditLogs from './AuditLogs'

const original = api.defaults.adapter
const client = new QueryClient()
const createdAt = '2026-05-01T20:00:00Z'
const user = { id: 2, email: 'test@example.invalid', role: 'STUDENT', active: true, profileConfigured: true, passwordConfigured: false, createdAt }
const event = { id: 5, actorId: 2, actorEmail: user.email, actorType: 'USER', entityType: 'STUDENT', entityId: 41, action: 'UPDATED', createdAt }
function mount(audit = false, row = user) {
  const calls: { path: string; params: unknown; body: unknown }[] = []
  useSession.setState({ session: { token: crypto.randomUUID(), expiresAt: Date.now() + 600000,
    account: { ...user, id: 1, role: 'TPO_ADMIN' } } })
  api.defaults.adapter = async config => {
    calls.push({ path: config.url!, params: config.params, body: config.data && JSON.parse(config.data) })
    const data = config.url?.endsWith('/options') ? { actions: ['UPDATED'], actorTypes: ['USER'], entityTypes: ['STUDENT'] }
      : config.url === '/audit-logs/5' ? { ...event, details: { previous: { cgpa: 6, password: 'secret' }, updated: { cgpa: 8, name: { token: 'secret' } } } }
      : config.method === 'post' ? { ...row, createdAt: null, passwordConfigured: undefined }
      : { content: [audit ? event : row], page: 0, size: 10, totalElements: 1 }
    return { config, data, status: 200, statusText: '', headers: {} }
  }
  render(<MemoryRouter initialEntries={['/?actorId=2']}><QueryClientProvider client={client}>
    {audit ? <AuditLogs /> : <Accounts />}</QueryClientProvider></MemoryRouter>)
  return calls
}
afterEach(() => { cleanup(); client.clear(); endSession(); api.defaults.adapter = original })
async function click(text: string) { fireEvent.click(await screen.findByText(text)) }

test('self deactivation is unavailable', async () => {
  mount(false, { ...user, role: 'TPO_ADMIN', id: 1 })
  await click('Manage')
  expect(screen.queryByText('Deactivate')).toBeNull()
  expect(screen.getByText(/cannot deactivate/)).toBeTruthy()
})
test('unlinked accounts need a profile and status changes require confirmation', async () => {
  const calls = mount(false, { ...user, profileConfigured: false })
  await click('Manage')
  expect(screen.queryByText('Send invitation')).toBeNull()
  await click('Deactivate')
  expect(calls).toHaveLength(1)
  await click('Confirm deactivate')
  await waitFor(() => expect(calls).toContainEqual(expect.objectContaining({ path: '/users/2/status', body: { active: false } })))
})
test('invite uses the account ID only after confirmation', async () => {
  const calls = mount()
  await click('Manage')
  await click('Send invitation')
  expect(calls).toHaveLength(1)
  await click('Confirm invitation')
  await waitFor(() => expect(calls.some(c => c.path === '/auth/invitations/2')).toBe(true))
})
test('creation submits only email and role', async () => {
  const calls = mount()
  await click('Create account')
  fireEvent.change(screen.getByLabelText('Email'), { target: { value: user.email } })
  fireEvent.change(screen.getByLabelText(/Account role/), { target: { value: 'STUDENT' } })
  await click('Create')
  await screen.findByText('Account #2')
  expect(calls.find(c => c.body)?.body).toEqual({ email: user.email, role: 'STUDENT' })
})
test('audit validates entity pairs, preserves actor and fetches safe details on demand', async () => {
  const calls = mount(true)
  fireEvent.change(await screen.findByLabelText('Entity ID'), { target: { value: '41' } })
  await click('Apply')
  expect(screen.getByRole('alert').textContent).toContain('entity type')
  fireEvent.change(screen.getByLabelText(/Entity type/), { target: { value: 'STUDENT' } })
  await click('Apply')
  await waitFor(() => expect(calls.some(c => c.path === '/audit-logs' && JSON.stringify(c.params).includes('entityType'))).toBe(true))
  expect(calls.at(-1)?.params).toMatchObject({ actorId: '2', entityType: 'STUDENT', entityId: '41' })
  expect(calls.some(c => c.path === '/audit-logs/5')).toBe(false)
  await click('View event')
  await screen.findByText('previous')
  expect(screen.getByText('8')).toBeTruthy()
  expect(document.body.textContent).not.toContain('secret')
})
