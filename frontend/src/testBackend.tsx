import { QueryClientProvider } from '@tanstack/react-query'
import { render } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { vi } from 'vitest'
import { createQueryClient } from './api/queryClient.ts'
import { App } from './App.tsx'

type Answer = () => Response

export const json = (body: unknown): Answer => () => Response.json(body)

export const noContent: Answer = () => new Response(null, { status: 204 })

export const problem =
  (status: number, code: string, detail: string, errors?: Record<string, string>): Answer =>
  () =>
    new Response(JSON.stringify({ status, code, detail, errors }), {
      status,
      headers: { 'Content-Type': 'application/problem+json' },
    })

export const technician = json({ username: 'tech', role: 'TECHNICIAN' })
export const supervisor = json({ username: 'super', role: 'SUPERVISOR' })

/** Answers requests like "GET /api/sets". Tests may replace an answer later. */
export function fakeBackend(answers: Record<string, Answer>) {
  document.cookie = 'XSRF-TOKEN=token-1'
  const fetchMock = vi.fn(async (path: string, init?: RequestInit) => {
    const answer = answers[`${init?.method ?? 'GET'} ${path}`]
    if (!answer) {
      throw new Error(`No answer for ${init?.method ?? 'GET'} ${path}`)
    }
    return answer()
  })
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

export function renderApp(path: string) {
  render(
    <QueryClientProvider client={createQueryClient()}>
      <MemoryRouter initialEntries={[path]}>
        <App />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}
