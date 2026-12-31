import { queryOptions, useQuery, type QueryClient } from '@tanstack/react-query'
import { ApiError, get } from './client.ts'
import type { User } from './types.ts'

export interface Session {
  user: User | null
  /** The server ended the session, so the login page explains why it appears. */
  expired: boolean
}

export const sessionQuery = queryOptions({
  queryKey: ['session'],
  queryFn: loadSession,
  staleTime: Infinity,
})

async function loadSession(): Promise<Session> {
  try {
    return { user: await get<User>('/api/auth/me'), expired: false }
  } catch (error) {
    if (isNotLoggedIn(error)) {
      return { user: null, expired: false }
    }
    throw error
  }
}

export function isNotLoggedIn(error: unknown): boolean {
  return error instanceof ApiError && error.code === 'NOT_LOGGED_IN'
}

/** Also forgets all loaded data, so the next user does not see it. */
export function endSession(queryClient: QueryClient, expired: boolean) {
  queryClient.setQueryData(sessionQuery.queryKey, { user: null, expired })
  queryClient.removeQueries({
    predicate: (query) => query.queryKey[0] !== sessionQuery.queryKey[0],
  })
}

/** Only decides what is shown. The backend checks the role of every request. */
export function useIsSupervisor(): boolean {
  const session = useQuery(sessionQuery)
  return session.data?.user?.role === 'SUPERVISOR'
}
