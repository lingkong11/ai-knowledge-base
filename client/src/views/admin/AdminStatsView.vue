<template>
  <div class="admin-stats">
    <!-- 统计卡片 -->
    <el-row :gutter="16" class="stats-row">
      <el-col :span="6">
        <el-card shadow="hover" class="stat-card">
          <div class="stat-icon users"><el-icon><User /></el-icon></div>
          <div class="stat-info">
            <div class="stat-num">{{ stats.userCount || 0 }}</div>
            <div class="stat-label">总用户数</div>
          </div>
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card shadow="hover" class="stat-card">
          <div class="stat-icon admins"><el-icon><UserFilled /></el-icon></div>
          <div class="stat-info">
            <div class="stat-num">{{ stats.adminCount || 0 }}</div>
            <div class="stat-label">管理员</div>
          </div>
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card shadow="hover" class="stat-card">
          <div class="stat-icon kb"><el-icon><Collection /></el-icon></div>
          <div class="stat-info">
            <div class="stat-num">{{ stats.knowledgeBaseCount || 0 }}</div>
            <div class="stat-label">知识库总数</div>
          </div>
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card shadow="hover" class="stat-card">
          <div class="stat-icon logs"><el-icon><Document /></el-icon></div>
          <div class="stat-info">
            <div class="stat-num">{{ stats.logCount || 0 }}</div>
            <div class="stat-label">操作日志</div>
          </div>
        </el-card>
      </el-col>
    </el-row>

    <!-- 快速入口 -->
    <el-row :gutter="16" class="quick-links">
      <el-col :span="8">
        <el-card shadow="hover" class="quick-card" @click="router.push('/admin/users')">
          <el-icon class="quick-icon"><User /></el-icon>
          <div class="quick-text">用户管理</div>
          <div class="quick-desc">查看/禁用/删除用户</div>
        </el-card>
      </el-col>
      <el-col :span="8">
        <el-card shadow="hover" class="quick-card" @click="router.push('/admin/knowledge')">
          <el-icon class="quick-icon"><Collection /></el-icon>
          <div class="quick-text">知识库管理</div>
          <div class="quick-desc">全局知识库管理</div>
        </el-card>
      </el-col>
      <el-col :span="8">
        <el-card shadow="hover" class="quick-card" @click="router.push('/admin/logs')">
          <el-icon class="quick-icon"><Document /></el-icon>
          <div class="quick-text">操作日志</div>
          <div class="quick-desc">查看所有操作记录</div>
        </el-card>
      </el-col>
    </el-row>

    <!-- 最近操作 -->
    <el-card class="recent-logs" shadow="hover">
      <template #header>
        <span>最近操作记录</span>
        <el-button type="primary" text @click="router.push('/admin/logs')">
          查看全部 <el-icon><ArrowRight /></el-icon>
        </el-button>
      </template>

      <el-table :data="recentLogs" stripe v-loading="loading">
        <el-table-column prop="username" label="用户" width="120" />
        <el-table-column prop="description" label="操作" min-width="200" />
        <el-table-column prop="resourceType" label="资源类型" width="120">
          <template #default="{ row }">
            <el-tag size="small">{{ row.resourceType }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="httpMethod" label="方法" width="80">
          <template #default="{ row }">
            <el-tag :type="methodColor(row.httpMethod)" size="small">{{ row.httpMethod }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="result" label="结果" width="80">
          <template #default="{ row }">
            <el-tag :type="row.result === 'SUCCESS' ? 'success' : 'danger'" size="small">
              {{ row.result === 'SUCCESS' ? '成功' : '失败' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="createdAt" label="时间" width="170">
          <template #default="{ row }">
            {{ formatDate(row.createdAt) }}
          </template>
        </el-table-column>
      </el-table>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { User, UserFilled, Collection, Document, ArrowRight } from '@element-plus/icons-vue'
import { getStats } from '@/api/admin'

const router = useRouter()
const loading = ref(false)
const recentLogs = ref<any[]>([])
const stats = reactive({
  userCount: 0,
  adminCount: 0,
  knowledgeBaseCount: 0,
  logCount: 0
})

function formatDate(iso: string) {
  return new Date(iso).toLocaleString('zh-CN')
}

function methodColor(method: string) {
  const map: Record<string, string> = {
    GET: 'info', POST: 'success', PUT: 'warning', DELETE: 'danger'
  }
  return map[method] || 'info'
}

async function loadStats() {
  loading.value = true
  try {
    const result: any = await getStats()
    Object.assign(stats, result)
    recentLogs.value = result.recentLogs || []
  } catch {
    // ignore
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  loadStats()
})
</script>

<style scoped>
.admin-stats {}

.stats-row {
  margin-bottom: 20px;
}

.stat-card {
  display: flex;
  align-items: center;
  gap: 16px;
}

.stat-icon {
  width: 48px;
  height: 48px;
  border-radius: 12px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 24px;
  color: #fff;
}

.stat-icon.users { background: linear-gradient(135deg, #667eea, #764ba2); }
.stat-icon.admins { background: linear-gradient(135deg, #f093fb, #f5576c); }
.stat-icon.kb { background: linear-gradient(135deg, #4facfe, #00f2fe); }
.stat-icon.logs { background: linear-gradient(135deg, #43e97b, #38f9d7); }

.stat-num {
  font-size: 28px;
  font-weight: bold;
  color: #303133;
}

.stat-label {
  font-size: 13px;
  color: #909399;
  margin-top: 4px;
}

.quick-links {
  margin-bottom: 20px;
}

.quick-card {
  cursor: pointer;
  transition: all 0.2s;
  text-align: center;
}

.quick-card:hover {
  transform: translateY(-2px);
  box-shadow: 0 4px 12px rgba(0,0,0,0.1);
}

.quick-icon {
  font-size: 32px;
  color: #409eff;
  margin-bottom: 8px;
}

.quick-text {
  font-size: 16px;
  font-weight: 500;
  color: #303133;
  margin-bottom: 4px;
}

.quick-desc {
  font-size: 13px;
  color: #909399;
}

.recent-logs {
  margin-top: 20px;
}
</style>
