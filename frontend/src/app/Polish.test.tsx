import { act, cleanup, fireEvent, render, screen } from '@testing-library/react'
import { afterEach, expect, test, vi } from 'vitest'
import { Pagination } from '@/components/shared/Pagination'
import { Toast } from '@/components/ui/toast'
import { Table } from '@/components/ui/table'
import { PageBoundary } from '@/layouts/PageBoundary'
import { DirectoryTable } from '@/components/shared/directory'

afterEach(() => {
  cleanup()
  vi.restoreAllMocks()
  vi.useRealTimers()
})

test('directory settings preserve identity and actions while hiding optional fields', () => {
  render(<DirectoryTable caption="Members" columns={['Name','Role','Actions']}
    result={{ page: 0, size: 10, totalElements: 1, content: ['Member'] }} page={vi.fn()}
    row={name => <tr key={name}><td>{name}</td><td>Student</td><td>View</td></tr>} />)
  const table = screen.getByRole('table')
  expect(screen.queryByLabelText('Show Name')).toBeNull()
  expect(screen.queryByLabelText('Show Actions')).toBeNull()
  fireEvent.click(screen.getByLabelText('Show Role'))
  fireEvent.click(screen.getByLabelText('Compact rows'))
  expect(table.dataset.hidden).toBe('2')
  expect(table.dataset.density).toBe('compact')
  fireEvent.click(screen.getByText('Restore defaults'))
  expect(table.dataset.hidden).toBe('')
  expect(table.dataset.density).toBe('comfortable')
})

test('first and last use zero-based indices even with a partial final page', () => {
  const change = vi.fn()
  render(<Pagination page={2} size={10} totalElements={41} onPageChange={change} />)
  expect(screen.getByText('Page 3 of 5')).toBeTruthy()
  fireEvent.click(screen.getByLabelText('Last page'))
  fireEvent.click(screen.getByLabelText('First page'))
  expect(change.mock.calls).toEqual([[4], [0]])
})

test('column controls follow scroll position and disappear when the table fits', () => {
  render(<Table caption="Students"><tbody /></Table>)
  const region = screen.getByRole('region')
  expect(screen.queryByText('More columns')).toBeNull()
  Object.defineProperties(region, { clientWidth: { value: 300 }, scrollWidth: { value: 540, configurable: true } })
  region.scrollBy = vi.fn()
  fireEvent.scroll(region)
  expect(screen.getByLabelText('Scroll Students left').hasAttribute('disabled')).toBe(true)
  fireEvent.click(screen.getByLabelText('Scroll Students right'))
  expect(region.scrollBy).toHaveBeenCalledWith({ left: 240 })
  region.scrollLeft = 240
  fireEvent.scroll(region)
  expect(screen.getByLabelText('Scroll Students right').hasAttribute('disabled')).toBe(true)
  region.scrollLeft = 0
  Object.defineProperty(region, 'scrollWidth', { value: 300 })
  fireEvent.scroll(region)
  expect(screen.queryByText('More columns')).toBeNull()
})

test('notification remains while hovered or focused and expires after both leave', () => {
  vi.useFakeTimers()
  const dismiss = vi.fn()
  render(<Toast message="Saved" onDismiss={dismiss} />)
  const button = screen.getByLabelText('Dismiss notification')
  fireEvent.mouseEnter(button)
  act(() => vi.advanceTimersByTime(6000))
  fireEvent.focus(button)
  fireEvent.mouseLeave(button)
  act(() => vi.advanceTimersByTime(6000))
  expect(dismiss).not.toHaveBeenCalled()
  fireEvent.blur(button)
  act(() => vi.advanceTimersByTime(5000))
  expect(dismiss).toHaveBeenCalledTimes(1)
})

test('a replacement notification starts with a fresh timer', () => {
  vi.useFakeTimers()
  const dismiss = vi.fn()
  const view = render(<Toast message="First" onDismiss={dismiss} />)
  fireEvent.focus(screen.getByLabelText('Dismiss notification'))
  view.rerender(<Toast message="Second" onDismiss={dismiss} />)
  act(() => vi.advanceTimersByTime(5000))
  expect(dismiss).toHaveBeenCalledTimes(1)
})

test('a failed screen hides internal errors and allows a different route to render', () => {
  function Broken(): never { throw new Error('internal diagnostic') }
  vi.spyOn(console, 'error').mockImplementation(() => {})
  const view = render(<PageBoundary key="one"><Broken /></PageBoundary>)
  expect(screen.getByRole('alert').textContent).not.toContain('internal diagnostic')
  view.rerender(<PageBoundary key="two">Recovered</PageBoundary>)
  expect(screen.getByText('Recovered')).toBeTruthy()
})
