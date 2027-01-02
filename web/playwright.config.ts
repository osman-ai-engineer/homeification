import { defineConfig } from '@playwright/test';

// These tests drive a real browser against the whole of Homeification: website, backend and database.
// Start it first (see the README), then run `npm run e2e`.
export default defineConfig({
  testDir: './e2e',
  outputDir: './test-results',
  // The second one writes a whole run's result on Technology's "Test results" page.
  reporter: [['list'], ['./e2e/results-reporter.ts']],
  // Every spec starts the demo over, and they share one database: one at a time.
  workers: 1,
  // A test walks a long part of the journey, and a busy or slower computer needs more than the usual
  // 30 seconds for it. Each check inside a test still has only 5 seconds.
  timeout: 120_000,
  use: {
    baseURL: process.env.HOMEIFICATION_URL ?? 'http://localhost:8080',
    channel: 'chrome',
  },
});
