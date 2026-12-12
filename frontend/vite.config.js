import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// The backend sees one origin, also when a phone opens the dev server by the computer's network address (dev:lan).
const backend = { target: 'http://localhost:8080', changeOrigin: true, headers: { origin: 'http://localhost:5173' } }

export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: {
      '/api': backend,
      '/uploads': backend,
      '/images': backend,
      '/ws': { ...backend, ws: true },
    },
  },
  test: {
    environment: 'jsdom',
    setupFiles: ['src/test/setup.js'],
    globals: false,
  },
})
