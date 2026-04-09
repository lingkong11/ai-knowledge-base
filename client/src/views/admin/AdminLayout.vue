<template>
  <el-container class="admin-layout">
    <!-- 侧边栏 -->
    <el-aside width="220px" class="admin-sidebar">
      <div class="sidebar-header">
        <el-icon><Setting /></el-icon>
        <span>系统管理</span>
      </div>

      <el-menu
        :default-active="activeMenu"
        router
        class="admin-menu"
      >
        <el-menu-item index="/admin/stats">
          <el-icon><DataAnalysis /></el-icon>
          <span>仪表盘</span>
        </el-menu-item>
        <el-menu-item index="/admin/users">
          <el-icon><User /></el-icon>
          <span>用户管理</span>
        </el-menu-item>
        <el-menu-item index="/admin/knowledge">
          <el-icon><Collection /></el-icon>
          <span>知识库管理</span>
        </el-menu-item>
        <el-menu-item index="/admin/logs">
          <el-icon><Document /></el-icon>
          <span>操作日志</span>
        </el-menu-item>
        <el-menu-item index="/admin/statistics">
          <el-icon><ChatLineRound /></el-icon>
          <span>问答统计</span>
        </el-menu-item>
      </el-menu>

      <!-- 底部返回 -->
      <div class="sidebar-footer">
        <el-button text @click="router.push('/knowledge')">
          <el-icon><ArrowLeft /></el-icon>
          返回前台
        </el-button>
      </div>
    </el-aside>

    <!-- 主内容 -->
    <el-container>
      <el-header class="admin-header">
        <div class="admin-title">{{ pageTitle }}</div>
        <div class="admin-info">
          <el-tag type="danger" size="small">
            <el-icon><Warning /></el-icon>
            管理员模式
          </el-tag>
          <span class="admin-user">{{ userStore.username }}</span>
        </div>
      </el-header>

      <el-main class="admin-main">
        <router-view />
      </el-main>
    </el-container>
  </el-container>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Setting, DataAnalysis, User, Collection, Document, ArrowLeft, Warning, ChatLineRound } from '@element-plus/icons-vue'
import { useUserStore } from '@/stores/user'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const activeMenu = computed(() => route.path)
const pageTitle = computed(() => {
  const titles: Record<string, string> = {
    '/admin/stats': '系统仪表盘',
    '/admin/users': '用户管理',
    '/admin/knowledge': '知识库管理',
    '/admin/logs': '操作日志',
    '/admin/statistics': '问答统计'
  }
  return titles[route.path] || '管理后台'
})
</script>

<style scoped>
.admin-layout {
  height: 100vh;
}

.admin-sidebar {
  background: #001529;
  color: #fff;
  display: flex;
  flex-direction: column;
}

.sidebar-header {
  height: 60px;
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 0 16px;
  font-size: 15px;
  font-weight: bold;
  color: #fff;
  border-bottom: 1px solid rgba(255,255,255,0.1);
}

.admin-menu {
  flex: 1;
  background: transparent;
  border-right: none;
}

.admin-main {
  background: #f5f5f5;
  padding: 20px;
}

.admin-header {
  background: #fff;
  border-bottom: 1px solid #eee;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 24px;
}

.admin-title {
  font-size: 18px;
  font-weight: 500;
}

.admin-info {
  display: flex;
  align-items: center;
  gap: 12px;
}

.admin-user {
  font-size: 13px;
  color: #909399;
}

.sidebar-footer {
  padding: 12px 16px;
  border-top: 1px solid rgba(255,255,255,0.1);
}
</style>
