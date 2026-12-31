import { defineConfig } from 'vitest/config'
import react from '@vitejs/plugin-react'

// In development every /api request goes to the Spring Boot backend.
export default defineConfig({
  plugins: [react()],
  server: {
    proxy: {
      '/api': 'http://localhost:8081',
    },
  },
  test: {
    environment: 'jsdom',
    setupFiles: './src/test/setup.ts',
    globals: true,
  },
})
