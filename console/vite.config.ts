/// <reference types="vitest/config" />
import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';
import tailwindcss from '@tailwindcss/vite';

// The console is delivered by the server (ADR-003): `npm run build` writes static files to dist/, which the
// server serves from the same HTTPS origin as the API. No development proxy: the server's exact-Origin rule
// (SECURITY_ARCHITECTURE §2) stays the only rule for changing requests.
export default defineConfig({
  plugins: [react(), tailwindcss()],
  build: {
    outDir: 'dist',
    emptyOutDir: true,
    sourcemap: false,
    // No inline scripts or styles: the server's content policy permits only own files.
    assetsInlineLimit: 0,
  },
  test: {
    environment: 'jsdom',
    setupFiles: ['./src/test/setup.ts'],
    include: ['src/**/*.test.{ts,tsx}'],
    restoreMocks: true,
    // A test may wait up to 10 s for each step under load (test/setup.ts), so it gets 60 s instead of 5 s.
    testTimeout: 60_000,
  },
});
