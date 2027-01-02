// Vite configuration for BAP Bank Frontend (Customer Portal + Backoffice Portal).
// Runs locally on http://localhost:5173 and talks to Spring Boot on http://localhost:8080.
import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    strictPort: true, // Fail fast if port 5173 is occupied so CORS config stays consistent.
  },
});
