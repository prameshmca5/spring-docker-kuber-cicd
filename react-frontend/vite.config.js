import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

// https://vite.dev/config/
export default defineConfig({
  plugins: [react()],
  // `npm run dev`: send /api to the gateway (kubectl -n sit port-forward
  // svc/api-gateway 8080:8080), same origin as in the cluster where the
  // frontend's nginx proxies /api/. So no service needs CORS.
  server: {
    proxy: {
      '/api': 'http://localhost:8080',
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
})
