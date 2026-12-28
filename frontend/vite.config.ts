/// <reference types="vitest/config" />
import { fileURLToPath } from 'node:url'
import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import { quasar, transformAssetUrls } from '@quasar/vite-plugin'

export default defineConfig({
  plugins: [vue({ template: { transformAssetUrls } }), quasar()],
  // Duas páginas: o GRP e, à parte, o portal do fornecedor (/portal/), que não leva nada das telas internas
  build: {
    rollupOptions: {
      input: {
        grp: fileURLToPath(new URL('./index.html', import.meta.url)),
        portal: fileURLToPath(new URL('./portal/index.html', import.meta.url)),
      },
    },
  },
  server: {
    // Em desenvolvimento, as chamadas /api vão para o backend Spring Boot
    proxy: { '/api': 'http://localhost:8080' },
  },
  test: {
    environment: 'jsdom',
    setupFiles: './src/test/setup.ts',
    server: { deps: { inline: ['quasar'] } },
  },
})
