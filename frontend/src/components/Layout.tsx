import { useMutation, useQueryClient } from '@tanstack/react-query'
import { NavLink, Outlet } from 'react-router'
import { post } from '../api/client.ts'
import { endSession } from '../api/session.ts'
import type { User } from '../api/types.ts'
import { ChangeError } from './errors.tsx'
import { Button } from './ui.tsx'

const PAGES = [
  { path: '/sets', label: 'Sets' },
  { path: '/washer-loads', label: 'Washer loads' },
  { path: '/inspection', label: 'Inspection' },
  { path: '/sterilizer-loads', label: 'Sterilizer loads' },
  { path: '/issue', label: 'Issue to case' },
  { path: '/recalls', label: 'Recalls' },
]

export function Layout({ user }: { user: User }) {
  const queryClient = useQueryClient()
  const logOut = useMutation({
    mutationFn: async () => {
      await post('/api/auth/logout')
      endSession(queryClient, false)
    },
  })

  return (
    <>
      <a href="#content" className="sr-only focus:not-sr-only focus:block focus:p-3">
        Skip to content
      </a>
      <header className="border-b border-slate-300 bg-white">
        <div className="mx-auto flex max-w-6xl flex-wrap items-center gap-x-4 gap-y-2 px-4 py-3">
          <span className="font-semibold">Sterile Processing Tracker</span>
          <nav aria-label="Main" className="flex flex-wrap gap-1">
            {PAGES.map((page) => (
              <NavLink
                key={page.path}
                to={page.path}
                className="flex min-h-11 items-center rounded-md px-2 hover:bg-slate-100 aria-[current=page]:bg-teal-800 aria-[current=page]:text-white"
              >
                {page.label}
              </NavLink>
            ))}
          </nav>
          <div className="ml-auto flex items-center gap-3">
            <span className="text-sm">
              {user.username} ({user.role === 'SUPERVISOR' ? 'supervisor' : 'technician'})
            </span>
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
        className="mx-auto max-w-6xl p-4 outline-none [&_td_a]:font-medium [&_td_a]:text-teal-900 [&_td_a]:whitespace-nowrap [&_td_a]:underline"
      >
        <Outlet />
      </main>
      <Disclaimer />
    </>
  )
}

export function Disclaimer() {
  return (
    <footer className="mx-auto max-w-6xl p-4 text-sm text-slate-600">
      Educational project, not certified medical software. Never enter patient data.
    </footer>
  )
}
