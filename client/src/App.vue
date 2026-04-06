<template>
  <el-container class="app-container">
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
      </el-menu>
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
import { ref, computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import axios from 'axios'

const route = useRoute()
const router = useRouter()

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
    await axios.post('/api/knowledge', createForm.value)
    ElMessage.success('创建成功')
    createDialogVisible.value = false
    router.go(0) // 刷新页面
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
}

.logo {
  height: 64px;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  font-size: 20px;
  font-weight: bold;
  color: #fff;
}

.sidebar-menu {
  border-right: none;
  background: transparent;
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
</style>
