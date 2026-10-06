import { fileURLToPath, URL } from 'node:url'

import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import vueDevTools from 'vite-plugin-vue-devtools'
import AutoImport from 'unplugin-auto-import/vite'
import Components from 'unplugin-vue-components/vite'
import { ElementPlusResolver } from 'unplugin-vue-components/resolvers'

// https://vite.dev/config/
export default defineConfig({
  plugins: [
    vue(),
    vueDevTools(),
    // Element Plus 按需引入：模板里的 el-* 组件与样式由 Components 自动注册，
    // 相比全量引入（978KB JS + 356KB CSS）只打包实际用到的组件
    AutoImport({
      resolvers: [ElementPlusResolver()],
      dts: false,
    }),
    Components({
      resolvers: [ElementPlusResolver()],
      dts: false,
    }),
  ],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url)),
    },
  },
  //前端连接后端
  server: {
    port: 5173,
    proxy:{
      '/api':{
        target:'http://localhost:8080',
        changeOrigin:true,
      },
      '/audio':{
        target:'http://localhost:8080',
        changeOrigin:true,
      }
    }
  },
  build: {
    // 大依赖拆分为独立 vendor chunk：主包更小、依赖不变时缓存命中更高
    // （本项目为 rolldown-vite，manualChunks 仅支持函数形式）
    rollupOptions: {
      output: {
        manualChunks(id) {
          if (!id.includes('node_modules')) return undefined
          if (id.includes('element-plus') || id.includes('@element-plus')) return 'vendor-element'
          if (id.includes('vue-router') || id.includes('pinia') || id.includes('/vue/') || id.includes('@vue')) {
            return 'vendor-vue'
          }
          if (id.includes('marked') || id.includes('dompurify')) return 'vendor-ai'
          return undefined
        },
      },
    },
  },
})
