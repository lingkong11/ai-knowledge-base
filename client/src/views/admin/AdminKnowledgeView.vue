<template>
  <div class="admin-kb">
    <!-- 操作栏 -->
    <div class="toolbar">
      <el-input
        v-model="keyword"
        placeholder="搜索知识库名称"
        style="width: 280px"
        clearable
        @keyup.enter="loadKbs"
      >
        <template #prefix>
          <el-icon><Search /></el-icon>
        </template>
      </el-input>
      <el-button type="primary" @click="loadKbs">搜索</el-button>
    </div>

    <!-- 表格 -->
    <el-table :data="knowledgeBases" v-loading="loading" stripe>
      <el-table-column prop="name" label="名称" min-width="180">
        <template #default="{ row }">
          <div class="kb-name">{{ row.name }}</div>
          <div class="kb-desc">{{ row.description || '无描述' }}</div>
        </template>
      </el-table-column>

      <el-table-column prop="ownerId" label="创建者" width="120">
        <template #default="{ row }">
          <el-tag size="small" type="info">{{ row.ownerId?.substring(0, 8) }}...</el-tag>
        </template>
      </el-table-column>

      <el-table-column prop="status" label="状态" width="90">
        <template #default="{ row }">
          <el-tag :type="row.status === 'ACTIVE' ? 'success' : 'info'" size="small">
            {{ row.status === 'ACTIVE' ? '活跃' : '停用' }}
          </el-tag>
        </template>
      </el-table-column>

      <el-table-column prop="documentCount" label="文档" width="80" align="center" />
      <el-table-column prop="chunkCount" label="切片" width="80" align="center" />

      <el-table-column prop="createdAt" label="创建时间" width="170">
        <template #default="{ row }">
          {{ formatDate(row.createdAt) }}
        </template>
      </el-table-column>

      <el-table-column label="操作" width="120" fixed="right">
        <template #default="{ row }">
          <el-button size="small" type="danger" @click="forceDelete(row)">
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
        @change="loadKbs"
      />
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Search } from '@element-plus/icons-vue'
import { getAllKnowledgeBases, forceDeleteKb } from '@/api/admin'

const keyword = ref('')
const page = ref(1)
const pageSize = ref(10)
const total = ref(0)
const loading = ref(false)
const knowledgeBases = ref<any[]>([])

function formatDate(iso: string) {
  return new Date(iso).toLocaleString('zh-CN')
}

async function loadKbs() {
  loading.value = true
  try {
    const result: any = await getAllKnowledgeBases(page.value - 1, pageSize.value, keyword.value)
    knowledgeBases.value = result.content || []
    total.value = result.totalElements || 0
  } catch (e: any) {
    ElMessage.error(e.message || '加载失败')
  } finally {
    loading.value = false
  }
}

async function forceDelete(row: any) {
  try {
    await ElMessageBox.confirm(
      `确定强制删除知识库「${row.name}」吗？所有文档和切片将被永久删除！`,
      '危险操作',
      { type: 'error', confirmButtonText: '确认删除' }
    )
    await forceDeleteKb(row.id)
    ElMessage.success('删除成功')
    loadKbs()
  } catch (e: any) {
    if (e !== 'cancel') {
      ElMessage.error(e.message || '删除失败')
    }
  }
}

onMounted(() => {
  loadKbs()
})
</script>

<style scoped>
.admin-kb {}

.toolbar {
  display: flex;
  gap: 12px;
  margin-bottom: 16px;
}

.kb-name {
  font-weight: 500;
  color: #303133;
}

.kb-desc {
  font-size: 12px;
  color: #909399;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  max-width: 200px;
}

.pagination {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}
</style>
