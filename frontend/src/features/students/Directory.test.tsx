import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { afterEach, expect, test, vi } from 'vitest'
import { AxiosError } from 'axios'
import { api } from '@/api/client'
import { endSession, useSession } from '@/stores/session'
import Branches from '@/features/branches/Branches'
import Students from './Students'
import { StudentForm } from './StudentForm'
import { ImportStudents } from './ImportStudents'
import { csvHeaders } from './data'

const original = api.defaults.adapter
const client = new QueryClient()
const user = { id: 77, active: true, role: 'STUDENT', email: 'student@example.invalid', profileConfigured: false }
const branch = { id: 3, code: 'CSE', name: 'Computing', active: true,
  createdAt: '2026-01-01T00:00:00Z', updatedAt: '2026-01-01T00:00:00Z' }
const record = { id: 17, userId: user.id, rollNo: 'S1', fullName: 'Test Student', branchName: branch.name,
  branchCode: branch.code, email: user.email, cgpa: 8.5, batchYear: 2028, backlogs: 0,
  verified: false, active: true, passwordConfigured: false }

type Request = { path: string; method: string; body: unknown; params: Record<string, unknown> }
const page = (item: unknown) => ({ content: [item], size: 10, page: 0, totalElements: 1 })

function mount(view: React.ReactNode, handle: (request: Request) => unknown = () => undefined) {
  const calls: Request[] = []
  useSession.setState({ session: { account: { ...user, role: 'TPO_ADMIN', profileConfigured: true },
    token: crypto.randomUUID(), expiresAt: Date.now() + 900000 } })
  api.defaults.adapter = async config => {
    const request = { path: config.url!, method: config.method!, params: config.params,
      body: typeof config.data === 'string' ? JSON.parse(config.data) : config.data }
    calls.push(request)
    const defaults: Record<string, unknown> = {
      '/branches': page(branch), '/branches/3': branch, '/branches/options': [branch],
      '/students': page(record), '/students/17': record, '/users': page(user),
    }
    const data = handle(request) ?? defaults[request.path]
    const response = { data, config, status: 200, statusText: '', headers: {} }
    if (data === 409) throw new AxiosError('Conflict', undefined, config, undefined,
      { ...response, status: 409, data: { detail: 'Duplicate roll number' } })
    return response
  }
  render(<QueryClientProvider client={client}>{view}</QueryClientProvider>)
  return calls
}

afterEach(() => {
  cleanup()
  client.clear()
  endSession()
  api.defaults.adapter = original
})

const click = (text: string) => fireEvent.click(screen.getByText(text))
const change = (label: string, value: string) => fireEvent.change(screen.getByLabelText(label), { target: { value } })

test('branch rename sends only the name and status requires confirmation', async () => {
  const calls = mount(<Branches />)
  fireEvent.click(await screen.findByText('CSE'))
  fireEvent.click(await screen.findByText('Rename'))
  expect((screen.getByLabelText('Branch code') as HTMLInputElement).readOnly).toBe(true)
  change('Branch name', 'Computer Science')
  click('Save branch')
  await screen.findByText('Branch renamed')
  expect(calls).toContainEqual(expect.objectContaining({ path: '/branches/3', method: 'put', body: { name: 'Computer Science' } }))
  click('CSE')
  fireEvent.click(await screen.findByText('Deactivate'))
  expect(calls.some(c => c.path.endsWith('/status'))).toBe(false)
  click('Deactivate')
  await waitFor(() => expect(calls).toContainEqual(expect.objectContaining({ path: '/branches/3/status', body: { active: false } })))
})

test('student search sends server filters and keeps false verification', async () => {
  const calls = mount(<Students />)
  await screen.findByText(record.fullName)
  change('Branch code', 'CSE')
  change('Batch year', '2028')
  change('Verification', 'false')
  change('Sort by', 'cgpa')
  change('Direction', 'desc')
  change('Search name or roll number', 'S1')
  click('Apply')
  await waitFor(() => expect(calls.at(-1)?.params).toMatchObject({
    page: 0, search: 'S1', batchYear: '2028', branchCode: 'CSE', verified: 'false', sortBy: 'cgpa', direction: 'desc',
  }))
})

test('retry after a profile conflict reuses the account and sends no email', async () => {
  let attempt = 0
  const done = vi.fn()
  const calls = mount(<StudentForm close={vi.fn()} done={done} />, request => {
    if (request.path === '/users') return user
    if (request.path === '/students') return ++attempt === 1 ? 409 : record
  })
  await screen.findByLabelText('Branch')
  change('Student email', user.email)
  change('Full name', record.fullName)
  change('Roll number', 'duplicate')
  change('Branch', 'CSE')
  change('Batch year', '2028')
  change('CGPA', '8.5')
  click('Create profile')
  await screen.findByText('Duplicate roll number')
  change('Roll number', 'S1')
  click('Create profile')
  await waitFor(() => expect(done).toHaveBeenCalledWith(record))
  expect(calls.filter(c => c.method === 'post').map(c => c.path)).toEqual(['/users', '/students', '/students'])
  expect(calls.at(-1)?.body).toMatchObject({ userId: 77, rollNo: 'S1', cgpa: 8.5 })
})

test('account picker restricts choices to active unlinked students', async () => {
  const calls = mount(<StudentForm close={vi.fn()} done={vi.fn()} />)
  click('Existing account')
  fireEvent.click(await screen.findByText(user.email))
  expect(calls.find(c => c.path === '/users')?.params).toMatchObject({
    role: 'STUDENT', active: true, profileConfigured: false,
  })
  expect(screen.queryByLabelText('Student email')).toBeNull()
})

test('academic edits keep the current inactive branch and send only editable fields', async () => {
  const done = vi.fn()
  const calls = mount(<StudentForm student={record} close={vi.fn()} done={done} />,
    c => c.path === '/branches/options' ? [] : record)
  await screen.findByText('CSE (inactive, current)')
  change('CGPA', '9.2')
  click('Save academics')
  await waitFor(() => expect(done).toHaveBeenCalled())
  expect(calls.at(-1)).toMatchObject({ method: 'put', path: '/students/17/academics',
    body: { batchYear: 2028, cgpa: 9.2, backlogs: 0, branchCode: 'CSE' } })
  expect(calls.at(-1)?.body).not.toHaveProperty('userId')
})

test('verification targets the profile, invitation targets the account', async () => {
  let current = record
  const calls = mount(<Students />, c => {
    if (c.path.endsWith('/verification')) current = { ...current, verified: true }
    if (c.path.startsWith('/students/')) return current
  })
  fireEvent.click(await screen.findByText(record.fullName))
  fireEvent.click(await screen.findByText('Verify'))
  click('Confirm verification')
  await screen.findByText('Student verified')
  expect(calls.some(c => c.path === '/students/17/verification' && c.method === 'put')).toBe(true)
  expect(screen.queryByText('Verify')).toBeNull()
  click('Send invitation')
  expect(calls.some(c => c.method === 'post')).toBe(false)
  click('Send email')
  await screen.findByText('Invitation sent')
  expect(calls.some(c => c.path === '/auth/invitations/77' && c.method === 'post')).toBe(true)
})

test('configured accounts cannot be invited again', async () => {
  mount(<Students />, c => c.path === '/students/17' ? { ...record, passwordConfigured: true } : undefined)
  fireEvent.click(await screen.findByText(record.fullName))
  await screen.findByText('Configured')
  expect(within(screen.getByRole('dialog')).queryByText('Send invitation')).toBeNull()
})

test('partial import uses multipart data and shows each field error without double counting', async () => {
  const saved = vi.fn()
  const calls = mount(<ImportStudents close={vi.fn()} saved={saved} />, () => ({
    totalRows: 2, successfulRows: 1, failedRows: 1,
    errors: [{ rowNumber: 3, field: 'cgpa', message: 'Invalid CGPA' }, { rowNumber: 3, field: 'email', message: 'Missing email' }],
  }))
  const file = new File([csvHeaders + '\nstudent@example.invalid,S1,Test Student,CSE,2028,8.5,0\nbad,S2,Test Two,CSE,2028,11,0'], 'students.csv', { type: 'text/csv' })
  const input = screen.getByLabelText('CSV file')
  fireEvent.change(input, { target: { files: [file] } })
  fireEvent.submit(input.closest('form')!)
  await screen.findByText('2 rows · 1 imported · 1 failed')
  expect(screen.getAllByText(/Row 3/)).toHaveLength(2)
  expect(calls[0]?.path).toBe('/students/import')
  expect((calls[0]?.body as FormData).get('file')).toBe(file)
  expect(saved).toHaveBeenCalledTimes(1)
})
