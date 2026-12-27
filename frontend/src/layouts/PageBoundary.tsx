import { Component, type ReactNode } from 'react'
import { Button } from '@/components/ui/button'

// Keep navigation and sign-out available if a page fails to render.
export class PageBoundary extends Component<{ children: ReactNode }> {
  state = { failed: false }

  static getDerivedStateFromError() {
    return { failed: true }
  }

  render() {
    if (!this.state.failed) return this.props.children
    return <section role="alert" className="mx-auto grid max-w-lg gap-4 rounded-xl border bg-card p-6">
      <h1 className="text-xl font-semibold">This page couldn't open</h1>
      <p>Choose another section or reload the application. Reloading clears unsaved changes and requires signing in again.</p>
      <Button onClick={() => window.location.reload()}>Reload application</Button>
    </section>
  }
}
