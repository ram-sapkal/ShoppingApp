import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

export default defineConfig({
  plugins: [react()],
  server: {
    port: 5174,
    host: 'localhost',
    // Proxies /api to the Java backend in local dev so port 5174 works with zero CORS edits.
    proxy: {
      '/api': {
        target: process.env.VITE_DEV_PROXY_TARGET || 'http://localhost:8081',
        changeOrigin: true,
        // Same-origin dev proxy: strip Origin so backend CORS allow-list doesn't reject proxied requests.
        configure: (proxy) => {
          proxy.on('proxyReq', (proxyReq) => {
            proxyReq.removeHeader('origin');
          });
        },
      },
    },
  },
});
