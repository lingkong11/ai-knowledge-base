import { createApp } from 'vue'
import { createPinia } from 'pinia'
import ElementPlus from 'element-plus'
import 'element-plus/dist/index.css'
import './styles/theme.css'
import * as ElementPlusIconsVue from '@element-plus/icons-vue'
import App from './App.vue'
import router from './router'
import { useUserStore } from './stores/user'

const app = createApp(App)

// Pinia 状态管理
const pinia = createPinia()
app.use(pinia)

// 初始化用户状态（在 Pinia 挂载后）
const userStore = useUserStore()
userStore.init()

// Vue Router
app.use(router)

// Element Plus
app.use(ElementPlus)

// 注册所有 Element Plus 图标（全局可用）
for (const [key, component] of Object.entries(ElementPlusIconsVue)) {
  app.component(key, component)
}

// 全局错误处理
app.config.errorHandler = (err, instance, info) => {
  console.error('[Global Error]', err, info)
}

app.mount('#app')
