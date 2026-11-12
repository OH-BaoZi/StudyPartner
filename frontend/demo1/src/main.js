import { createApp } from 'vue'
import App from './App.vue'
import router from './router'
import { createPinia } from 'pinia'

// Element Plus 按需引入（vite.config 里由 unplugin 自动注册模板组件）。
// 指令式 API（ElMessage 等）的样式需手动引入一次；页面里的具名导入配合该样式全局可用
import { ElMessage } from 'element-plus'
import 'element-plus/es/components/message/style/css'
import 'element-plus/es/components/message-box/style/css'

// 全局样式
import '@/assets/styles/reset.scss'
import '@/assets/styles/common.scss'

// 自定义指令
import vReveal from '@/directives/reveal'

const app = createApp(App)

app.use(createPinia())
app.use(router)

// 注册全局指令: v-reveal (滚动上滑显示)
app.directive('reveal', vReveal)

// 全局错误兜底：渲染异常不白屏，给出可感知提示而非静默失败
app.config.errorHandler = (err, instance, info) => {
  console.error('[全局异常]', info, err)
  ElMessage.error('页面出现了一点问题，请刷新重试')
}

app.mount('#app')
