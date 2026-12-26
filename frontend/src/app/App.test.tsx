import { act, cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { afterEach, expect, test, vi } from 'vitest'
import { App } from '@/app/App'

afterEach(() => {
  cleanup()
  vi.useRealTimers()
})

const button = (name: string) => screen.getByRole('button', { name }) as HTMLButtonElement

test('renders the component preview and switches to foundations', () => {
  render(<App />)
  expect(screen.getByRole('heading', {
    level: 1,
    name: 'Component library',
  })).toBeTruthy()
  expect(button('Saving').disabled).toBe(true)
  expect(button('Disabled').disabled).toBe(true)
  fireEvent.click(button('Foundations'))
  expect(screen.getByRole('heading', { name: 'Typography' })).toBeTruthy()
  expect(screen.queryByRole('table')).toBeNull()
})

test('validates input and dismisses the success toast', () => {
  render(<App />)
  fireEvent.click(button('Validate'))
  const input = screen.getByLabelText('Student name')
  expect(input.getAttribute('aria-describedby')).toBe(screen.getByRole('alert').id)
  fireEvent.change(input, { target: { value: 'Maya' } })
  fireEvent.click(button('Validate'))
  expect(screen.queryByRole('alert')).toBeNull()
  expect(screen.getByText('Sample form validated')).toBeTruthy()
  fireEvent.click(button('Dismiss notification'))
  expect(screen.queryByText('Sample form validated')).toBeNull()
})

test('notifications expire automatically', () => {
  vi.useFakeTimers()
  render(<App />)
  fireEvent.click(button('Show notification'))
  expect(screen.getByText('Sample notification sent')).toBeTruthy()
  act(() => vi.advanceTimersByTime(5000))
  expect(screen.queryByText('Sample notification sent')).toBeNull()
})

test('confirmation clears input only after explicit approval', () => {
  render(<App />)
  const input = screen.getByLabelText('Student name') as HTMLInputElement
  fireEvent.change(input, { target: { value: 'Maya' } })
  fireEvent.click(button('Delete'))
  fireEvent.click(button('Cancel'))
  expect(input.value).toBe('Maya')
  fireEvent.click(button('Delete'))
  fireEvent.click(button('Delete input'))
  expect(input.value).toBe('')
})

test('Escape closes details and restores keyboard focus', async () => {
  render(<App />)
  const opener = button('View Ananya Rao')
  opener.focus()
  fireEvent.click(opener)
  fireEvent.keyDown(screen.getByRole('dialog', { name: 'Ananya Rao' }), { key: 'Escape' })
  await waitFor(() => expect(document.activeElement).toBe(opener))
  expect(screen.queryByRole('dialog')).toBeNull()
})

test('handles the partial last page and resets preview state', () => {
  render(<App />)
  expect(button('Previous page').disabled).toBe(true)
  fireEvent.click(button('Next page'))
  expect(screen.getByText('4–5 of 5')).toBeTruthy()
  expect(button('Next page').disabled).toBe(true)
  fireEvent.click(button('Reset preview'))
  expect(screen.getByText('1–3 of 5')).toBeTruthy()
})

test('loading, empty and failed states replace data until retry', () => {
  render(<App />)
  const select = screen.getByRole('combobox', { name: 'Table state' })
  fireEvent.change(select, { target: { value: 'Loading' } })
  expect(screen.getByText('Loading students')).toBeTruthy()
  fireEvent.change(select, { target: { value: 'Empty' } })
  expect(screen.getByText('No students found')).toBeTruthy()
  fireEvent.change(select, { target: { value: 'Error' } })
  expect(screen.queryByRole('table')).toBeNull()
  fireEvent.click(button('Retry'))
  expect(screen.getByRole('table', { name: 'Sample students' })).toBeTruthy()
})
