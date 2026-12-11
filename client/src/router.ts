import { createRouter, createWebHistory } from 'vue-router';
import DashboardView from './views/DashboardView.vue';
import KnowledgeView from './views/KnowledgeView.vue';
import DocumentsView from './views/DocumentsView.vue';
import ChatView from './views/ChatView.vue';
import ModelView from './views/ModelView.vue';
import AdminView from './views/AdminView.vue';
import AuthView from './views/AuthView.vue';
import { tokenStore } from './stores/auth';

export const router = createRouter({
    history: createWebHistory(),
    routes: [
        { path: '/', redirect: '/dashboard' },
        { path: '/login', name: 'login', component: AuthView, meta: { title: '登录', public: true } },
        { path: '/register', name: 'register', component: AuthView, meta: { title: '注册', public: true } },
        { path: '/dashboard', name: 'dashboard', component: DashboardView, meta: { title: '工作台' } },
        { path: '/knowledge', name: 'knowledge', component: KnowledgeView, meta: { title: '知识库' } },
        { path: '/documents', name: 'documents', component: DocumentsView, meta: { title: '文档管理' } },
        { path: '/chat', name: 'chat', component: ChatView, meta: { title: '智能问答' } },
        { path: '/model', name: 'model', component: ModelView, meta: { title: '模型与配置' } },
        { path: '/admin', name: 'admin', component: AdminView, meta: { title: '管理后台' } },
    ],
});

router.beforeEach((to) => {
  const loggedIn = !!tokenStore.get();
  if (!to.meta.public && !loggedIn) {
    return { name: 'login' };
  }
  if ((to.name === 'login' || to.name === 'register') && loggedIn) {
    return { name: 'dashboard' };
  }
  return true;
});
