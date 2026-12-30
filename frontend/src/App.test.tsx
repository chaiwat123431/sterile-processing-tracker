import { render, screen } from '@testing-library/react'
import { expect, test } from 'vitest'
import App from './App.tsx'

test('shows the application title', () => {
  render(<App />)

  expect(
    screen.getByRole('heading', { name: 'Sterile Processing Tracker' }),
  ).toBeDefined()
})
