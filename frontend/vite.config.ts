import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

// In development the browser only talks to Vite (port 5173). Vite forwards /api to Spring Boot,
// so the session cookie is same-origin and SameSite=Lax just works.
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: {
      '/api': 'http://localhost:8080',
    },
  },
})
