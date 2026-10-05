import { createApp } from 'vue'
import App from './App.vue'
import router from './router'
import { createPinia } from 'pinia'

// Element Plus
import ElementPlus from 'element-plus'
import 'element-plus/dist/index.css'
import zhCn from 'element-plus/dist/locale/zh-cn.mjs'

// 全局样式
import '@/assets/styles/reset.scss'
import '@/assets/styles/common.scss'

// 自定义指令
import vReveal from '@/directives/reveal'

const app = createApp(App)

app.use(createPinia())
app.use(router)
app.use(ElementPlus, { locale: zhCn })

// 注册全局指令: v-reveal (滚动上滑显示)
app.directive('reveal', vReveal)

app.mount('#app')
