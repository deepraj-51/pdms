import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { QueryClientProvider } from '@tanstack/react-query'
import { queryClient } from '@/stores/session'
import { BrowserRouter } from 'react-router'
import { AppRoutes } from '@/routes/AppRoutes'
import { readEntry } from '@/features/auth/entry'
import './index.css'

const root = document.getElementById('root')
if (!root) throw new Error('Missing application root')

const initial = readEntry()
const Preview = import.meta.env.DEV && location.pathname === '/components'
  ? (await import('@/app/App')).App : null

createRoot(root).render(
  <StrictMode>
    <QueryClientProvider client={queryClient}>
      {Preview ? <Preview /> : <BrowserRouter><AppRoutes initial={initial} /></BrowserRouter>}
    </QueryClientProvider>
  </StrictMode>,
)
