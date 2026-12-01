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
})
