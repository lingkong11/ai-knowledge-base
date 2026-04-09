<template>
  <!-- 未登录：显示登录页 -->
  <LoginView v-if="!isAppReady || !userStore.isAuthenticated" />
  
  <!-- 已登录：显示主应用布局 -->
  <el-container v-else class="app-container">
    <!-- 侧边栏 -->
    <el-aside width="240px" class="sidebar">
      <div class="logo">
        <el-icon><Collection /></el-icon>
        <span>AI知识库</span>
      </div>

      <el-menu
        :default-active="activeMenu"
        router
        class="sidebar-menu"
      >
        <el-menu-item index="/knowledge">
          <el-icon><Folder /></el-icon>
          <span>知识库管理</span>
        </el-menu-item>
        <el-menu-item index="/documents">
          <el-icon><Document /></el-icon>
          <span>文档管理</span>
        </el-menu-item>
        <el-menu-item index="/chat">
          <el-icon><ChatDotRound /></el-icon>
          <span>智能问答</span>
        </el-menu-item>
        <el-menu-item index="/settings">
          <el-icon><Setting /></el-icon>
          <span>系统设置</span>
        </el-menu-item>

        <!-- 仅 ADMIN 显示系统管理入口 -->
        <el-menu-item
          v-if="userStore.isAdmin"
          index="/admin"
          @click="router.push('/admin')"
        >
          <el-icon><Tools /></el-icon>
          <span>系统管理</span>
        </el-menu-item>
      </el-menu>

      <!-- 底部用户信息 -->
      <div class="user-info">
        <el-dropdown @command="handleUserCommand" trigger="click">
          <div class="user-trigger">
            <el-avatar :size="32" :icon="UserFilled" />
            <div class="user-detail">
              <div class="username">{{ userStore.username || '未登录' }}</div>
              <div class="role-tag">{{ userStore.user?.role === 'ADMIN' ? '管理员' : '普通用户' }}</div>
            </div>
            <el-icon class="arrow"><ArrowDown /></el-icon>
          </div>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item command="profile">
                <el-icon><User /></el-icon>
                个人信息
              </el-dropdown-item>
              <el-dropdown-item command="logout" divided>
                <el-icon><SwitchButton /></el-icon>
                退出登录
              </el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </div>
    </el-aside>

    <!-- 主内容区 -->
    <el-container>
      <el-header class="header">
        <div class="header-title">{{ pageTitle }}</div>
        <div class="header-actions">
          <el-button type="primary" @click="showCreateDialog" v-if="activeMenu === '/knowledge'">
            <el-icon><Plus /></el-icon>
            新建知识库
          </el-button>
        </div>
      </el-header>

      <el-main class="main">
        <router-view />
      </el-main>
    </el-container>

    <!-- 新建知识库对话框 -->
    <el-dialog v-model="createDialogVisible" title="新建知识库" width="500px">
      <el-form :model="createForm" label-width="100px">
        <el-form-item label="名称" required>
          <el-input v-model="createForm.name" placeholder="请输入知识库名称" />
        </el-form-item>
        <el-form-item label="描述">
          <el-input v-model="createForm.description" type="textarea" placeholder="请输入描述" />
        </el-form-item>
        <el-form-item label="切片大小">
          <el-input-number v-model="createForm.chunkSize" :min="100" :max="2000" :step="100" />
        </el-form-item>
        <el-form-item label="切片重叠">
          <el-input-number v-model="createForm.chunkOverlap" :min="0" :max="500" :step="50" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createDialogVisible = false">取消</el-button>
        <el-button type="primary" @click="createKnowledgeBase">确定</el-button>
      </template>
    </el-dialog>
  </el-container>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { UserFilled, ArrowDown, User, SwitchButton, Tools } from '@element-plus/icons-vue'
import { useUserStore } from './stores/user'
import { knowledgeApi } from './api'
import LoginView from './views/LoginView.vue'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

// 标记 App 是否已完成初始化（解决响应式时序问题）
const isAppReady = ref(false)

// 组件挂载后标记就绪
onMounted(() => {
  // 延迟一下确保响应式系统完全激活
  setTimeout(() => {
    isAppReady.value = true
  }, 0)
})

const activeMenu = computed(() => route.path)
const pageTitle = computed(() => {
  const titles: Record<string, string> = {
    '/knowledge': '知识库管理',
    '/documents': '文档管理',
    '/chat': '智能问答',
    '/settings': '系统设置'
  }
  return titles[route.path] || 'AI知识库'
})

// 用户菜单操作
async function handleUserCommand(command: string) {
  if (command === 'logout') {
    await userStore.logout()
    ElMessage.success('已退出登录')
    // 不需要手动跳转，模板会根据 isAuthenticated 自动切换到登录页
  } else if (command === 'profile') {
    ElMessage.info('个人信息功能开发中...')
  }
}

// 新建知识库
const createDialogVisible = ref(false)
const createForm = ref({
  name: '',
  description: '',
  chunkSize: 500,
  chunkOverlap: 50
})

const showCreateDialog = () => {
  createForm.value = { name: '', description: '', chunkSize: 500, chunkOverlap: 50 }
  createDialogVisible.value = true
}

const createKnowledgeBase = async () => {
  if (!createForm.value.name) {
    ElMessage.warning('请输入知识库名称')
    return
  }

  try {
    await knowledgeApi.create(createForm.value)
    ElMessage.success('创建成功')
    createDialogVisible.value = false
    router.go(0)
  } catch (error: any) {
    ElMessage.error(error.message || '创建失败')
  }
}
</script>

<style scoped>
.app-container {
  height: 100vh;
}

.sidebar {
  background: #001529;
  color: #fff;
  display: flex;
  flex-direction: column;
}

.logo {
  height: 64px;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  font-size: 18px;
  font-weight: bold;
  color: #fff;
  border-bottom: 1px solid rgba(255, 255, 255, 0.1);
}

.sidebar-menu {
  border-right: none;
  background: transparent;
  flex: 1;
}

.header {
  background: #fff;
  border-bottom: 1px solid #eee;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 24px;
}

.header-title {
  font-size: 18px;
  font-weight: 500;
}

.main {
  background: #f5f5f5;
  padding: 24px;
}

/* 底部用户信息 */
.user-info {
  padding: 12px 16px;
  border-top: 1px solid rgba(255, 255, 255, 0.1);
}

.user-trigger {
  display: flex;
  align-items: center;
  gap: 10px;
  cursor: pointer;
  padding: 8px;
  border-radius: 6px;
  transition: background 0.2s;
}

.user-trigger:hover {
  background: rgba(255, 255, 255, 0.08);
}

.user-detail {
  flex: 1;
  min-width: 0;
}

.username {
  font-size: 13px;
  color: #fff;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  line-height: 1.3;
}

.role-tag {
  font-size: 11px;
  color: rgba(255, 255, 255, 0.5);
  line-height: 1.3;
}

.arrow {
  color: rgba(255, 255, 255, 0.5);
  font-size: 12px;
}
</style>