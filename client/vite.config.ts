import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

// No Docker o proxy aponta para o API gateway (http://gateway:8080), que
// expoe todos os endpoints sob /api e remove o prefixo ele mesmo — por isso
// o proxy NAO reescreve o path. Fora dele (npm run dev na host) o padrão é
// localhost:8080.
const gatewayTarget = process.env.API_PROXY_TARGET || 'http://localhost:8080'

export default defineConfig({
  plugins: [react()],
  server: {
    proxy: {
      '/api': {
        target: gatewayTarget,
        changeOrigin: true,
      },
    },
  },
})
