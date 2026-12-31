import { MutationCache, QueryCache, QueryClient } from '@tanstack/react-query'
import { ConnectionError } from './client.ts'
import { endSession, isNotLoggedIn } from './session.ts'

export function createQueryClient(): QueryClient {
  const queryClient: QueryClient = new QueryClient({
    queryCache: new QueryCache({ onError: checkSession }),
    mutationCache: new MutationCache({
      // One change can move many sets, so everything on screen is loaded again.
      // Returning the promise keeps the button busy until the new data is there.
      onSuccess: () => queryClient.invalidateQueries(),
      onError: (error) => {
        if (isNotLoggedIn(error)) {
          checkSession(error)
        } else {
          // After a version conflict the user must see the current data.
          void queryClient.invalidateQueries()
        }
      },
    }),
    defaultOptions: {
      queries: {
        retry: (failures, error) => error instanceof ConnectionError && failures < 2,
        networkMode: 'always',
      },
      // The default would hold a change while offline and send it later, when the
      // screen it was based on is old.
      mutations: { networkMode: 'always' },
    },
  })

  function checkSession(error: unknown) {
    if (isNotLoggedIn(error)) {
      endSession(queryClient, true)
    }
  }

  return queryClient
}
