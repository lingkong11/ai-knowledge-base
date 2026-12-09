/**
 * Vue Router 路由配置
 * 
 * 路由守卫说明：
 * - /login：公开
 * - /：需登录，重定向到 /knowledge
 * - /knowledge, /documents, /chat, /settings：需登录
 * - /admin/**：需登录 + ADMIN 角色
 */
import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'
import { useUserStore } from '../stores/user'

const routes: RouteRecordRaw[] = [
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
    path: '/documents',
    name: 'Documents',
    component: () => import('@/views/DocumentList.vue'),
    meta: { requiresAuth: true, title: '文档管理' }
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
  },

  // ─── 管理后台路由（需 ADMIN 角色）──────────────────────────────
  {
    path: '/admin',
    component: () => import('@/views/admin/AdminLayout.vue'),
    meta: { requiresAuth: true, requiresAdmin: true },
    children: [
      {
        path: '',
        redirect: '/admin/stats'
      },
      {
        path: 'stats',
        name: 'AdminStats',
        component: () => import('@/views/admin/AdminStatsView.vue'),
        meta: { title: '系统仪表盘' }
      },
      {
        path: 'users',
        name: 'AdminUsers',
        component: () => import('@/views/admin/AdminUserView.vue'),
        meta: { title: '用户管理' }
      },
      {
        path: 'knowledge',
        name: 'AdminKnowledge',
        component: () => import('@/views/admin/AdminKnowledgeView.vue'),
        meta: { title: '知识库管理' }
      },
      {
        path: 'logs',
        name: 'AdminLogs',
        component: () => import('@/views/admin/AdminLogView.vue'),
        meta: { title: '操作日志' }
      },
      {
        path: 'statistics',
        name: 'AdminStatistics',
        component: () => import('@/views/admin/AdminStatisticsView.vue'),
        meta: { title: '问答统计' }
      }
    ]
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

  // ADMIN 路由检查（仅 ADMIN 角色可访问）
  if (to.meta.requiresAdmin && !userStore.isAdmin) {
    next({ name: 'Knowledge' })
    return
  }

  next()
})

export default router
