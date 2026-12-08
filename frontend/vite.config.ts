import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

export default defineConfig({
  plugins: [react(), tailwindcss()],
  build: {
    // Spring Boot serves whatever is in this folder.
    outDir: '../target/classes/static',
    emptyOutDir: true,
  },
})
