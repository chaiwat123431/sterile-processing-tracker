import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vitest/config'

export default defineConfig({
  plugins: [react(), tailwindcss()],
  server: {
    // The browser sees one origin, so cookies and CSRF work without CORS rules.
    proxy: { '/api': process.env.BACKEND_URL ?? 'http://localhost:8080' },
  },
  test: {
    environment: 'jsdom',
    // The tests in e2e/ belong to Playwright.
    include: ['src/**/*.test.{ts,tsx}'],
    setupFiles: './src/testSetup.ts',
  },
})
