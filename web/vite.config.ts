/// <reference types="vitest/config" />
import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// While developing, the website runs on port 5173 and passes every /api request to the backend.
// In the finished package, the backend serves the website itself, so both share one address.
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: {
      '/api': 'http://localhost:8080',
      '/actuator': 'http://localhost:8080',
    },
  },
  build: {
    rolldownOptions: {
      output: {
        // React and the router go in a file of their own: they change rarely, so browsers keep them.
        codeSplitting: { groups: [{ name: 'react', test: /node_modules[\\/](react|react-dom|react-router|react-router-dom|scheduler)[\\/]/ }] },
      },
    },
  },
  test: {
    environment: 'jsdom',
    globals: true,
    setupFiles: './src/shared/test-setup.ts',
    include: ['src/**/*.test.tsx', 'src/**/*.test.ts'],
    // The longest page tests take a few seconds. On a computer that is busy with the other suites
    // they went over the usual five, and failed without anything being wrong.
    testTimeout: 20_000,
  },
});
