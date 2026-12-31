import { defineConfig, devices } from '@playwright/test'

const backendUrl = process.env.BACKEND_URL ?? 'http://localhost:8080'

// Needs the database of docker-compose.yml and DEMO_PASSWORD. The two servers are
// started here, or used as they are when they already run.
export default defineConfig({
  testDir: './e2e',
  timeout: 60_000,
  expect: { timeout: 10_000 },
  forbidOnly: !!process.env.CI,
  use: {
    ...devices['Desktop Chrome'],
    baseURL: 'http://localhost:5173',
    trace: 'retain-on-failure',
  },
  webServer: [
    {
      command: './mvnw -q spring-boot:run -Dspring-boot.run.profiles=demo',
      cwd: '../backend',
      url: `${backendUrl}/actuator/health`,
      timeout: 180_000,
      reuseExistingServer: !process.env.CI,
    },
    {
      command: 'npm run dev -- --strictPort',
      url: 'http://localhost:5173',
      reuseExistingServer: !process.env.CI,
    },
  ],
})
