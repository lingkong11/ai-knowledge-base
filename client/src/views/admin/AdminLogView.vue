<template>
  <div class="log-view">
    <!-- 筛选栏 -->
    <div class="filter-bar">
      <el-select v-model="resourceType" placeholder="资源类型" clearable style="width: 140px">
        <el-option label="全部" value="" />
        <el-option label="用户管理" value="ADMIN" />
        <el-option label="知识库" value="KNOWLEDGE_BASE" />
        <el-option label="文档" value="DOCUMENT" />
      </el-select>

      <el-date-picker
        v-model="dateRange"
        type="daterange"
        range-separator="至"
        start-placeholder="开始日期"
        end-placeholder="结束日期"
        value-format="YYYY-MM-DDTHH:mm:ss"
        style="width: 280px"
      />

      <el-button @click="resetFilters">重置</el-button>
      <el-button type="primary" @click="loadLogs">筛选</el-button>
    </div>

    <!-- 日志列表 -->
    <el-table :data="logs" v-loading="loading" stripe>
      <el-table-column prop="username" label="用户" width="120">
        <template #default="{ row }">
          <span class="username-cell">{{ row.username }}</span>
        </template>
      </el-table-column>

      <el-table-column prop="action" label="操作" width="150">
        <template #default="{ row }">
          <span class="action-cell">{{ row.action }}</span>
        </template>
      </el-table-column>

      <el-table-column prop="description" label="描述" min-width="200" />

      <el-table-column prop="resourceType" label="资源" width="130">
        <template #default="{ row }">
          <el-tag size="small" type="info">{{ row.resourceType }}</el-tag>
        </template>
      </el-table-column>

      <el-table-column prop="httpMethod" label="方法" width="80">
        <template #default="{ row }">
          <el-tag
            :type="methodType(row.httpMethod)"
            size="small"
          >{{ row.httpMethod }}</el-tag>
        </template>
      </el-table-column>

      <el-table-column prop="result" label="结果" width="80">
        <template #default="{ row }">
          <el-tag :type="row.result === 'SUCCESS' ? 'success' : 'danger'" size="small">
            {{ row.result === 'SUCCESS' ? '成功' : '失败' }}
          </el-tag>
        </template>
      </el-table-column>

      <el-table-column prop="clientIp" label="IP地址" width="130" />

      <el-table-column prop="createdAt" label="时间" width="170">
        <template #default="{ row }">
          {{ formatDate(row.createdAt) }}
        </template>
      </el-table-column>
    </el-table>

    <!-- 错误详情（失败时显示） -->
    <el-empty v-if="!loading && logs.length === 0" description="暂无操作记录" />

    <!-- 分页 -->
    <div class="pagination">
      <el-pagination
        v-model:current-page="page"
        v-model:page-size="pageSize"
        :total="total"
        :page-sizes="[20, 50, 100]"
        layout="total, sizes, prev, pager, next"
        @change="loadLogs"
      />
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue'
import { getLogs, type LogQuery } from '@/api/admin'

const resourceType = ref('')
const dateRange = ref<string[]>([])
const page = ref(1)
const pageSize = ref(20)
const total = ref(0)
const loading = ref(false)
const logs = ref<any[]>([])

function formatDate(iso: string) {
  return new Date(iso).toLocaleString('zh-CN')
}

function methodType(method: string) {
  const map: Record<string, string> = {
    GET: 'info', POST: 'success', PUT: 'warning', DELETE: 'danger'
  }
  return map[method] || 'info'
}

async function loadLogs() {
  loading.value = true
  try {
    const query: LogQuery = {
      page: page.value - 1,
      size: pageSize.value,
      resourceType: resourceType.value || undefined,
      startTime: dateRange.value?.[0] || undefined,
      endTime: dateRange.value?.[1] || undefined
    }
    const result: any = await getLogs(query)
    logs.value = result.content || []
    total.value = result.totalElements || 0
  } catch {
    logs.value = []
  } finally {
    loading.value = false
  }
}

function resetFilters() {
  resourceType.value = ''
  dateRange.value = []
  page.value = 1
  loadLogs()
}

onMounted(() => {
  loadLogs()
})
</script>

<style scoped>
.log-view {}

.filter-bar {
  display: flex;
  gap: 12px;
  align-items: center;
  margin-bottom: 16px;
  flex-wrap: wrap;
}

.username-cell {
  font-weight: 500;
  color: #409eff;
}

.action-cell {
  font-family: monospace;
  font-size: 12px;
  background: #f5f5f5;
  padding: 2px 6px;
  border-radius: 4px;
}

.pagination {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}
</style>
