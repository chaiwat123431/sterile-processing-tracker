import { useMutation, useQueryClient } from '@tanstack/react-query'
import { Link, matchPath, Outlet, useLocation, useNavigate } from 'react-router'
import { post } from '../api/client.ts'
import { endSession } from '../api/session.ts'
import type { User } from '../api/types.ts'
import { Brand } from './Brand.tsx'
import { Disclaimer } from './Disclaimer.tsx'
import { ChangeError } from './errors.tsx'
import { Button } from './ui.tsx'

const PAGES = [
  { path: '/overview', label: 'Overview' },
  { path: '/sets', label: 'Sets' },
  { path: '/washer-loads', label: 'Washing' },
  { path: '/inspection', label: 'Inspection' },
  { path: '/sterilizer-loads', label: 'Sterilizing' },
  { path: '/issue', label: 'Issue' },
  { path: '/recalls', label: 'Recalls' },
]

/** The menu entry of a page. A recall report belongs to the recalls, not to its load. */
function menuPath(pathname: string): string {
  return matchPath('/sterilizer-loads/:id/recall', pathname)
    ? '/recalls'
    : `/${pathname.split('/')[1]}`
}

export function Layout({ user }: { user: User }) {
  const queryClient = useQueryClient()
  const navigate = useNavigate()
  const currentPath = menuPath(useLocation().pathname)
  const logOut = useMutation({
    mutationFn: async () => {
      await post('/api/auth/logout')
      endSession(queryClient, false)
      // The next user starts at the overview, not on the last page of this user.
      navigate('/')
    },
  })

  return (
    <>
      <a href="#content" className="sr-only focus:not-sr-only focus:block focus:p-3">
        Skip to content
      </a>
      <header className="bg-brand text-white">
        <div className="mx-auto flex max-w-6xl flex-wrap items-center gap-x-4 gap-y-2 px-4 py-3">
          <Brand>
            <span className="hidden xl:inline">Sterile Processing Tracker</span>
            <span className="xl:hidden">SPT</span>
          </Brand>
          <nav aria-label="Main" className="order-last flex w-full flex-wrap gap-1 lg:order-none lg:w-auto">
            {PAGES.map((page) => (
              <Link
                key={page.path}
                to={page.path}
                aria-current={page.path === currentPath ? 'page' : undefined}
                className="flex min-h-11 items-center rounded-md px-2.5 hover:bg-primary aria-[current=page]:bg-white aria-[current=page]:font-medium aria-[current=page]:text-brand"
              >
                {page.label}
              </Link>
            ))}
          </nav>
          <div className="ml-auto flex items-center gap-3">
            <p className="text-right text-sm leading-tight">
              {user.username}
              <span className="block text-mint">
                {user.role === 'SUPERVISOR' ? 'Supervisor' : 'Technician'}
              </span>
            </p>
            <Button variant="secondary" disabled={logOut.isPending} onClick={() => logOut.mutate()}>
              Log out
            </Button>
          </div>
        </div>
        <ChangeError error={logOut.error} />
      </header>
      <main
        id="content"
        tabIndex={-1}
        className="mx-auto max-w-6xl px-4 py-6 outline-none [&_td_a]:whitespace-nowrap"
      >
        <Outlet />
      </main>
      <footer className="mx-auto max-w-6xl p-4 text-sm text-muted">
        <Disclaimer />
      </footer>
    </>
  )
}
