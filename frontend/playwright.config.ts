import { defineConfig } from '@playwright/test'

export default defineConfig({
  testDir: './tests',
  use: {
    baseURL: 'http://127.0.0.1:43074',
    browserName: 'chromium',
    headless: true,
  },
  webServer: {
    command: 'npm run dev -- --port 43074',
    port: 43074,
    reuseExistingServer: false,
  },
})
