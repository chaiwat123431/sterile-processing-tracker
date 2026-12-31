import { useId, type ComponentProps, type ReactNode } from 'react'

export function Page({ title, children }: { title: string; children: ReactNode }) {
  return (
    <div className="space-y-6">
      <title>{`${title} – Sterile Processing Tracker`}</title>
      <h1 className="text-2xl font-semibold">{title}</h1>
      {children}
    </div>
  )
}

export function Card({ title, children }: { title: string; children: ReactNode }) {
  const id = useId()
  return (
    <section
      aria-labelledby={id}
      className="space-y-4 rounded-lg border border-slate-300 bg-white p-4"
    >
      <h2 id={id} className="text-lg font-semibold">
        {title}
      </h2>
      {children}
    </section>
  )
}

const BUTTON_STYLES = {
  primary: 'bg-teal-800 text-white hover:bg-teal-900',
  secondary: 'border border-slate-400 bg-white text-slate-900 hover:bg-slate-100',
}

export function Button({
  variant = 'primary',
  type = 'button',
  ...props
}: ComponentProps<'button'> & { variant?: keyof typeof BUTTON_STYLES }) {
  return (
    <button
      type={type}
      className={`min-h-11 rounded-md px-4 font-medium disabled:cursor-not-allowed disabled:opacity-50 ${BUTTON_STYLES[variant]}`}
      {...props}
    />
  )
}

const CONTROL_STYLE =
  'min-h-11 w-full max-w-md rounded-md border border-slate-500 bg-white px-3 aria-invalid:border-red-700'

export function TextField({
  label,
  hint,
  error,
  ...props
}: ComponentProps<'input'> & { label: string; hint?: string; error?: string }) {
  const id = useId()
  return (
    <div className="space-y-1">
      <label htmlFor={id} className="block font-medium">
        {label}
      </label>
      <input
        id={id}
        className={CONTROL_STYLE}
        aria-describedby={`${id}-hint ${id}-error`}
        aria-invalid={error ? true : undefined}
        autoComplete="off"
        {...props}
      />
      <p id={`${id}-hint`} className="text-sm text-slate-600">
        {hint}
      </p>
      <p id={`${id}-error`} className="text-sm font-medium text-red-800">
        {error}
      </p>
    </div>
  )
}

export function SelectField({
  label,
  children,
  ...props
}: ComponentProps<'select'> & { label: string }) {
  const id = useId()
  return (
    <div className="space-y-1">
      <label htmlFor={id} className="block font-medium">
        {label}
      </label>
      <select id={id} className={CONTROL_STYLE} {...props}>
        {children}
      </select>
    </div>
  )
}

export function Table({
  label,
  columns,
  children,
}: {
  label: string
  columns: string[]
  children: ReactNode
}) {
  return (
    <div className="overflow-x-auto">
      <table aria-label={label} className="w-full text-left">
        <thead className="border-b border-slate-400 text-sm text-slate-700">
          <tr>
            {columns.map((column) => (
              <th key={column} scope="col" className="py-2 pr-4 font-medium">
                {column}
              </th>
            ))}
          </tr>
        </thead>
        <tbody className="divide-y divide-slate-200 [&_td]:py-3 [&_td]:pr-4">
          {children}
        </tbody>
      </table>
    </div>
  )
}

const TONES = {
  neutral: 'bg-slate-200 text-slate-900',
  info: 'bg-sky-100 text-sky-950',
  good: 'bg-green-100 text-green-950',
  warning: 'bg-amber-100 text-amber-950',
  bad: 'bg-red-100 text-red-950',
}

export type Tone = keyof typeof TONES

export function Badge({ tone, children }: { tone: Tone; children: ReactNode }) {
  return (
    <span
      className={`inline-block rounded px-2 py-0.5 text-sm font-medium whitespace-nowrap ${TONES[tone]}`}
    >
      {children}
    </span>
  )
}

/** Announced by screen readers when it appears. */
export function Notice({ tone, children }: { tone: Tone; children: ReactNode }) {
  return (
    <div role="status" className={`rounded-md p-3 ${TONES[tone]}`}>
      {children}
    </div>
  )
}
