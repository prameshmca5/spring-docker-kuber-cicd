import { defineConfig, loadEnv } from 'vite'
import react from '@vitejs/plugin-react'

// https://vite.dev/config/
export default defineConfig(({ mode }) => ({
  plugins: [react()],
  // `npm run dev`: /api goes to an api-gateway, same origin as in the cluster
  // (where nginx proxies /api/), so no service needs CORS. API_TARGET, from
  // .env.development.local (written by scripts/dev-connect.sh) or the shell:
  //   http://localhost:18080  SIT's gateway, forwarded by dev-connect.sh (default)
  //   http://localhost:8080   an api-gateway running in your IDE
  server: {
    proxy: {
      '/api': loadEnv(mode, process.cwd(), '').API_TARGET || 'http://localhost:18080',
    },
  },
  // `npm test` / `npm run test:coverage` (Vitest). coverage/lcov.info is read
  // by SonarQube (scripts/sonar-scan.sh); test-results/junit.xml by Jenkins.
  test: {
    environment: 'jsdom',
    setupFiles: ['./src/test/setup.js'],
    restoreMocks: true,
    reporters: ['default', 'junit'],
    outputFile: { junit: './test-results/junit.xml' },
    coverage: {
      provider: 'v8',
      reporter: ['text', 'lcov', 'html'],
      include: ['src/**/*.{js,jsx}'],
      exclude: ['src/main.jsx', 'src/test/**', 'src/**/*.test.{js,jsx}'],
    },
  },
}))
