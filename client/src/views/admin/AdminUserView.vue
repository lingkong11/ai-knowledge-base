<template>
  <div class="user-management">
    <!-- 操作栏 -->
    <div class="toolbar">
      <el-input
        v-model="keyword"
        placeholder="搜索用户名或邮箱"
        style="width: 280px"
        clearable
        @keyup.enter="search"
        @clear="search"
      >
        <template #prefix>
          <el-icon><Search /></el-icon>
        </template>
      </el-input>
      <el-button type="primary" @click="search">搜索</el-button>
    </div>

    <!-- 统计卡片 -->
    <div class="stats-row">
      <el-card shadow="hover" class="stat-card">
        <div class="stat-num">{{ stats.userCount || 0 }}</div>
        <div class="stat-label">总用户数</div>
      </el-card>
      <el-card shadow="hover" class="stat-card">
        <div class="stat-num admin">{{ stats.adminCount || 0 }}</div>
        <div class="stat-label">管理员</div>
      </el-card>
      <el-card shadow="hover" class="stat-card">
        <div class="stat-num kb">{{ stats.kbCount || 0 }}</div>
        <div class="stat-label">知识库数</div>
      </el-card>
    </div>

    <!-- 用户表格 -->
    <el-table :data="users" v-loading="loading" stripe>
      <el-table-column prop="username" label="用户名" min-width="120" />
      <el-table-column prop="email" label="邮箱" min-width="160" />
      <el-table-column prop="role" label="角色" width="100">
        <template #default="{ row }">
          <el-tag :type="row.role === 'ADMIN' ? 'danger' : 'info'" size="small">
            {{ row.role === 'ADMIN' ? '管理员' : '普通用户' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="status" label="状态" width="100">
        <template #default="{ row }">
          <el-tag :type="row.status === 'ENABLED' ? 'success' : 'danger'" size="small">
            {{ row.status === 'ENABLED' ? '启用' : '禁用' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="createdAt" label="注册时间" width="170">
        <template #default="{ row }">
          {{ formatDate(row.createdAt) }}
        </template>
      </el-table-column>
      <el-table-column prop="lastLoginAt" label="最后登录" width="170">
        <template #default="{ row }">
          {{ row.lastLoginAt ? formatDate(row.lastLoginAt) : '从未登录' }}
        </template>
      </el-table-column>
      <el-table-column label="操作" width="200" fixed="right">
        <template #default="{ row }">
          <el-button
            size="small"
            :type="row.status === 'ENABLED' ? 'warning' : 'success'"
            :disabled="row.id === currentUserId"
            @click="toggleStatus(row)"
          >
            {{ row.status === 'ENABLED' ? '禁用' : '启用' }}
          </el-button>
          <el-button
            size="small"
            type="danger"
            :disabled="row.id === currentUserId"
            @click="confirmDelete(row)"
          >
            删除
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <!-- 分页 -->
    <div class="pagination">
      <el-pagination
        v-model:current-page="page"
        v-model:page-size="pageSize"
        :total="total"
        :page-sizes="[10, 20, 50]"
        layout="total, sizes, prev, pager, next"
        @change="loadUsers"
      />
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Search } from '@element-plus/icons-vue'
import { getUsers, setUserStatus, deleteUser, getStats } from '@/api/admin'
import { useUserStore } from '@/stores/user'

const userStore = useUserStore()
const currentUserId = userStore.user?.id

const keyword = ref('')
const page = ref(1)
const pageSize = ref(10)
const total = ref(0)
const loading = ref(false)
const users = ref<any[]>([])
const stats = reactive({ userCount: 0, adminCount: 0, kbCount: 0 })

function formatDate(iso: string) {
  if (!iso) return ''
  return new Date(iso).toLocaleString('zh-CN')
}

async function loadUsers() {
  loading.value = true
  try {
    const result: any = await getUsers({
      page: page.value - 1,
      size: pageSize.value,
      keyword: keyword.value
    })
    users.value = result.content || []
    total.value = result.totalElements || 0
  } catch (e: any) {
    if (e.message?.includes('无权限') || e.message?.includes('403')) {
      ElMessage.error('无管理员权限，无法访问此页面')
    } else {
      ElMessage.error(e.message || '加载用户列表失败')
    }
  } finally {
    loading.value = false
  }
}

async function loadStats() {
  try {
    const result: any = await getStats()
    stats.userCount = result.userCount || 0
    stats.adminCount = result.adminCount || 0
    stats.kbCount = result.knowledgeBaseCount || 0
  } catch {
    // ignore
  }
}

function search() {
  page.value = 1
  loadUsers()
}

async function toggleStatus(row: any) {
  const newDisabled = row.status === 'ENABLED'
  try {
    await ElMessageBox.confirm(
      `确定${newDisabled ? '禁用' : '启用'}用户「${row.username}」吗？`,
      '确认操作',
      { type: 'warning' }
    )
    await setUserStatus(row.id, newDisabled)
    ElMessage.success(`${newDisabled ? '禁用' : '启用'}成功`)
    loadUsers()
  } catch (e: any) {
    if (e !== 'cancel') {
      ElMessage.error(e.message || '操作失败')
    }
  }
}

async function confirmDelete(row: any) {
  try {
    await ElMessageBox.confirm(
      `确定删除用户「${row.username}」吗？删除后将同时删除其所有知识库。此操作不可恢复！`,
      '危险操作',
      { type: 'error', confirmButtonText: '确认删除', cancelButtonText: '取消' }
    )
    await deleteUser(row.id)
    ElMessage.success('删除成功')
    loadUsers()
    loadStats()
  } catch (e: any) {
    if (e !== 'cancel') {
      ElMessage.error(e.message || '删除失败')
    }
  }
}

onMounted(() => {
  loadUsers()
  loadStats()
})
</script>

<style scoped>
.user-management {}

.toolbar {
  display: flex;
  gap: 12px;
  margin-bottom: 16px;
}

.stats-row {
  display: flex;
  gap: 16px;
  margin-bottom: 16px;
}

.stat-card {
  flex: 1;
  text-align: center;
}

.stat-num {
  font-size: 28px;
  font-weight: bold;
  color: #409eff;
}

.stat-num.admin {
  color: #f56c6c;
}

.stat-num.kb {
  color: #67c23a;
}

.stat-label {
  font-size: 13px;
  color: #909399;
  margin-top: 4px;
}

.pagination {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}
</style>
