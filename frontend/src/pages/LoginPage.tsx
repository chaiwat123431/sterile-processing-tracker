import { useMutation } from '@tanstack/react-query'
import type { FormEvent } from 'react'
import { ApiError, logIn } from '../api/client.ts'
import { Brand } from '../components/Brand.tsx'
import { Disclaimer } from '../components/Disclaimer.tsx'
import { ChangeError, ErrorBox } from '../components/errors.tsx'
import { Button, Notice, Page, TextField } from '../components/ui.tsx'

const STEPS = ['Wash', 'Inspect', 'Sterilize', 'Store', 'Use']

export function LoginPage({ expired }: { expired: boolean }) {
  // Every change loads the session again, so a successful login needs nothing else here.
  const login = useMutation({
    mutationFn: ({ username, password }: { username: string; password: string }) =>
      logIn(username, password),
  })

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    login.mutate({
      username: String(form.get('username')),
      password: String(form.get('password')),
    })
  }

  return (
    <div className="grid min-h-screen grid-rows-[auto_1fr] lg:grid-cols-2 lg:grid-rows-1">
      <Introduction />
      <main className="mx-auto w-full max-w-md px-4 py-10 lg:self-center">
        <Page title="Log in">
          {expired && (
            <Notice tone="warning">Your session has ended. Log in again to continue.</Notice>
          )}
          <form onSubmit={submit} className="space-y-3">
            <TextField label="Username" name="username" autoComplete="username" required autoFocus />
            <TextField
              label="Password"
              name="password"
              type="password"
              autoComplete="current-password"
              required
            />
            {login.error instanceof ApiError && login.error.code === 'LOGIN_FAILED' ? (
              <ErrorBox>Wrong username or password.</ErrorBox>
            ) : (
              <ChangeError error={login.error} />
            )}
            <Button type="submit" disabled={login.isPending}>
              Log in
            </Button>
          </form>
        </Page>
      </main>
    </div>
  )
}

function Introduction() {
  return (
    <section
      aria-label="About this app"
      className="flex flex-col justify-between gap-8 bg-brand p-8 text-white lg:p-12"
    >
      <Brand>Sterile Processing Tracker</Brand>
      <div className="max-w-lg space-y-8">
        <p className="text-3xl leading-tight font-semibold lg:text-4xl">
          Know where every instrument set is, and what it has been through.
        </p>
        <ol className="ml-1.5 space-y-5 border-l-2 border-mint">
          {STEPS.map((step) => (
            <li key={step} className="flex items-center gap-4 text-lg leading-none">
              <span aria-hidden="true" className="-ml-[7px] size-3 rounded-full bg-mint" />
              {step}
            </li>
          ))}
        </ol>
      </div>
      <div className="text-sm text-mint">
        <Disclaimer />
      </div>
    </section>
  )
}
