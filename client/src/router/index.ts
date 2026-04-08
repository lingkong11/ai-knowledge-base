/**
 * Vue Router 路由配置
 * 
 * 路由守卫说明：
 * - /login：公开
 * - /：需登录，重定向到 /knowledge
 * - /knowledge, /documents, /chat, /settings：需登录
 * - /admin/**：需登录 + ADMIN 角色
 */
import { createRouter, createWebHistory } from 'vue-router'
import { useUserStore } from '../stores/user'

const routes = [
  {
    path: '/login',
    name: 'Login',
    component: () => import('@/views/LoginView.vue'),
    meta: { requiresAuth: false, title: '登录' }
  },
  {
    path: '/',
    redirect: '/knowledge'
  },
  {
    path: '/knowledge',
    name: 'Knowledge',
    component: () => import('@/views/KnowledgeList.vue'),
    meta: { requiresAuth: true, title: '知识库管理' }
  },
  {
    path: '/knowledge/:id',
    name: 'Documents',
    component: () => import('@/views/DocumentList.vue'),
    meta: { requiresAuth: true, title: '文档管理' }
  },
  {
    path: '/chat',
    name: 'Chat',
    component: () => import('@/views/ChatView.vue'),
    meta: { requiresAuth: true, title: '智能问答' }
  },
  {
    path: '/settings',
    name: 'Settings',
    component: () => import('@/views/SettingsView.vue'),
    meta: { requiresAuth: true, title: '系统设置' }
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

// ─── 路由守卫 ───────────────────────────────────────────────────
router.beforeEach((to, _from, next) => {
  const userStore = useUserStore()

  // 初始化（首次访问时从 localStorage 恢复）
  if (!userStore.accessToken) {
    userStore.init()
  }

  const requiresAuth = to.meta.requiresAuth !== false

  // 需要认证但未登录 → 跳转登录
  if (requiresAuth && !userStore.isLoggedIn) {
    next({ name: 'Login', query: { redirect: to.fullPath } })
    return
  }

  // 已登录访问登录页 → 跳转首页
  if (to.name === 'Login' && userStore.isLoggedIn) {
    next({ name: 'Knowledge' })
    return
  }

  // ADMIN 路由检查（暂不实现，提前留好结构）
  // if (to.path.startsWith('/admin') && !userStore.isAdmin) {
  //   next({ name: 'Knowledge' })
  //   return
  // }

  next()
})

export default router
