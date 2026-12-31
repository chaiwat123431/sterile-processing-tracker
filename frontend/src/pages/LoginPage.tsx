import { useMutation } from '@tanstack/react-query'
import type { FormEvent } from 'react'
import { ApiError, logIn } from '../api/client.ts'
import { ChangeError, ErrorBox } from '../components/errors.tsx'
import { Disclaimer } from '../components/Layout.tsx'
import { Button, Notice, Page, TextField } from '../components/ui.tsx'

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
    <>
      <main className="mx-auto max-w-md p-4 pt-12">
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
      <Disclaimer />
    </>
  )
}
