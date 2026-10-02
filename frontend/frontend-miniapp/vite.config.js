import { fileURLToPath, URL } from 'node:url'
import { defineConfig } from 'vite'
import uni from '@dcloudio/vite-plugin-uni'

export default defineConfig({
  plugins: [uni()],
  resolve: {
    alias: {
      // @ 指向 src，和 demo1 的写法保持一致
      '@': fileURLToPath(new URL('./src', import.meta.url))
    }
  }
})
