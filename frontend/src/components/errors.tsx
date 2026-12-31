import type { UseQueryResult } from '@tanstack/react-query'
import type { ReactNode } from 'react'
import { describeChangeError, describeLoadError } from '../errorMessages.ts'

/** Shown when a change failed. */
export function ChangeError({ error }: { error: Error | null }) {
  return error && <ErrorBox>{describeChangeError(error)}</ErrorBox>
}

/** Shows the data of a query. Old data stays visible when loading it again fails. */
export function QueryResult<T>({
  query,
  children,
}: {
  query: UseQueryResult<T>
  children: (data: T) => ReactNode
}) {
  return (
    <>
      {query.error && <ErrorBox>{describeLoadError(query.error)}</ErrorBox>}
      {query.isPending && <p role="status">Loading…</p>}
      {query.data !== undefined && children(query.data)}
    </>
  )
}

export function ErrorBox({ children }: { children: ReactNode }) {
  return (
    <div role="alert" className="rounded-md border border-red-700 bg-red-50 p-3 text-red-950">
      {children}
    </div>
  )
}
