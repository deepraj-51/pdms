import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { afterEach, expect, test, vi } from 'vitest'
import { ThemePicker } from './appearance'

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
  localStorage.removeItem('placeflow.theme')
})

test('theme follows the system until the user chooses an override', () => {
  const media = Object.assign(new EventTarget(), { matches: true })
  vi.stubGlobal('matchMedia', () => media)
  render(<ThemePicker />)
  const theme = () => document.documentElement.dataset.theme
  expect(theme()).toBe('dark')
  const choose = (value: string) => fireEvent.change(screen.getByLabelText('Theme'), { target: { value } })
  choose('light')
  media.dispatchEvent(new Event('change'))
  expect(theme()).toBe('light')
  expect(localStorage.getItem('placeflow.theme')).toBe('light')
  choose('system')
  expect(theme()).toBe('dark')
  media.matches = false
  media.dispatchEvent(new Event('change'))
  expect(theme()).toBe('light')
})
