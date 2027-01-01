import type { ReactNode } from 'react'

/** The logo with the name of the app next to it. */
export function Brand({ children }: { children: ReactNode }) {
  return (
    <p className="flex items-center gap-2.5 font-semibold whitespace-nowrap">
      <img src="/logo.svg" alt="" className="size-8" />
      {children}
    </p>
  )
}
