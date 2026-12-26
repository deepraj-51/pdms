import { expect, test } from 'vitest'
import { parseApiBaseUrl } from '@/api/config'

test('normalizes the demo API URL', () => {
  expect(parseApiBaseUrl('http://127.0.0.1:8081/api/v1/')).toBe('http://127.0.0.1:8081/api/v1')
})

test.each(['file:///api/v1', 'https://example.org/api', 'https://example.org/api/v1?q=x'])(
  'rejects unsupported API configuration %s',
  value => expect(() => parseApiBaseUrl(value)).toThrow(),
)
