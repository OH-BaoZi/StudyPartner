import { fileURLToPath, URL } from 'node:url'

import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import vueDevTools from 'vite-plugin-vue-devtools'
import AutoImport from 'unplugin-auto-import/vite'
import Components from 'unplugin-vue-components/vite'
import { ElementPlusResolver } from 'unplugin-vue-components/resolvers'

// https://vite.dev/config/
export default defineConfig(({ mode }) => ({
  // 测试和开发服务分别缓存，避免测试预构建覆盖正在使用的开发依赖版本。
  cacheDir: mode === 'test' ? 'node_modules/.vite-vitest' : 'node_modules/.vite',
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
  optimizeDeps: {
    // v-loading 在懒加载页面中才被发现，提前预构建入口和样式以避免切页时返回 504。
    include: ['element-plus/es', 'element-plus/es/components/loading/style/css'],
  },
  test: {
    // 页面集成测试由 Vite 处理 Element Plus 引入的 CSS。
    server: { deps: { inline: ['element-plus'] } },
  },
  //前端连接后端
  server: {
    port: 5173,
    proxy:{
      '/api':{
        target:'http://localhost:8081',
        changeOrigin:true,
      },
      '/audio':{
        target:'http://localhost:8081',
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
}))
