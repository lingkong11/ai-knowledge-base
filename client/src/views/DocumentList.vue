<template>
  <div class="documents-page">
    <!-- 知识库选择器 -->
    <div class="kb-selector">
      <el-select 
        v-model="selectedKbId" 
        placeholder="请选择知识库"
        @change="handleKbChange"
        style="width: 300px"
      >
        <el-option
          v-for="kb in knowledgeBases"
          :key="kb.id"
          :label="kb.name"
          :value="kb.id"
        />
      </el-select>
      <el-button 
        v-if="selectedKbId" 
        type="primary" 
        @click="showUploadDialog = true"
      >
        <el-icon><Upload /></el-icon>
        上传文档
      </el-button>
    </div>

    <!-- 文档列表 -->
    <el-card v-if="selectedKbId" class="doc-list-card">
      <template #header>
        <div class="card-header">
          <span>文档列表</span>
          <span class="doc-count">{{ documents.length }} 个文档</span>
        </div>
      </template>

      <el-table 
        :data="documents" 
        v-loading="loading"
        style="width: 100%"
        @selection-change="handleSelectionChange"
      >
        <el-table-column type="selection" width="40" />
        
        <el-table-column label="文件名" min-width="200">
          <template #default="{ row }">
            <div class="file-name">
              <el-icon><Document /></el-icon>
              <span>{{ row.fileName }}</span>
            </div>
          </template>
        </el-table-column>

        <el-table-column prop="fileType" label="类型" width="80">
          <template #default="{ row }">
            <el-tag size="small">{{ row.fileType || '-' }}</el-tag>
          </template>
        </el-table-column>

        <el-table-column prop="fileSize" label="大小" width="100">
          <template #default="{ row }">
            {{ formatFileSize(row.fileSize) }}
          </template>
        </el-table-column>

        <el-table-column prop="status" label="状态" width="100">
          <template #default="{ row }">
            <el-tag 
              :type="getStatusType(row.status)"
              size="small"
            >
              {{ getStatusText(row.status) }}
            </el-tag>
          </template>
        </el-table-column>

        <el-table-column prop="createdAt" label="上传时间" width="180">
          <template #default="{ row }">
            {{ formatDate(row.createdAt) }}
          </template>
        </el-table-column>

        <el-table-column label="操作" width="150" fixed="right">
          <template #default="{ row }">
            <el-button 
              type="primary" 
              size="small" 
              text
              @click="viewChunks(row)"
            >
              切片
            </el-button>
            <el-button 
              type="danger" 
              size="small" 
              text
              @click="deleteDoc(row)"
            >
              删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>

      <!-- 批量操作 -->
      <div class="batch-actions" v-if="selectedDocs.length > 0">
        <el-button 
          type="danger" 
          size="small"
          @click="batchDelete"
        >
          批量删除 ({{ selectedDocs.length }})
        </el-button>
      </div>
    </el-card>

    <!-- 空状态 -->
    <el-empty 
      v-else-if="!loading"
      description="请先选择一个知识库"
    >
      <el-button type="primary" @click="$router.push('/knowledge')">
        前往知识库列表
      </el-button>
    </el-empty>

    <!-- 上传对话框 -->
    <el-dialog 
      v-model="showUploadDialog" 
      title="上传文档" 
      width="500px"
    >
      <el-upload
        class="upload-dialog"
        drag
        multiple
        :auto-upload="false"
        :on-change="handleFileChange"
        :file-list="fileList"
        :limit="10"
      >
        <el-icon class="el-icon--upload"><UploadFilled /></el-icon>
        <div class="el-upload__text">
          拖拽文件到此处，或<em>点击上传</em>
        </div>
        <template #tip>
          <div class="el-upload__tip">
            支持 PDF、Word、Excel、Markdown、TXT，单文件最大 100MB
          </div>
        </template>
      </el-upload>
      
      <template #footer>
        <el-button @click="showUploadDialog = false">取消</el-button>
        <el-button 
          type="primary" 
          @click="uploadFiles" 
          :loading="uploading"
          :disabled="fileList.length === 0"
        >
          上传
        </el-button>
      </template>
    </el-dialog>

    <!-- 切片查看对话框 -->
    <el-dialog 
      v-model="showChunksDialog" 
      title="文档切片" 
      width="700px"
    >
      <div v-if="chunksLoading" v-loading="true" style="height: 200px"></div>
      <el-empty v-else-if="chunks.length === 0" description="暂无切片" />
      <div v-else class="chunks-list">
        <div 
          v-for="(chunk, index) in chunks" 
          :key="index" 
          class="chunk-item"
        >
          <div class="chunk-header">
            <span class="chunk-index">切片 {{ index + 1 }}</span>
          </div>
          <div class="chunk-content">{{ chunk.content }}</div>
        </div>
      </div>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted, computed } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { UploadFilled, Document, Upload } from '@element-plus/icons-vue'
import { knowledgeApi, documentApi } from '../api'

const router = useRouter()

// State
const knowledgeBases = ref<any[]>([])
const selectedKbId = ref<string>('')
const documents = ref<any[]>([])
const loading = ref(false)
const uploading = ref(false)

// 批量选择
const selectedDocs = ref<any[]>([])

// 上传相关
const showUploadDialog = ref(false)
const fileList = ref<any[]>([])

// 切片查看
const showChunksDialog = ref(false)
const currentDoc = ref<any>(null)
const chunks = ref<any[]>([])
const chunksLoading = ref(false)

// 获取知识库列表
onMounted(async () => {
  try {
    knowledgeBases.value = await knowledgeApi.list()
    // 如果只有一个知识库，自动选中
    if (knowledgeBases.value.length === 1) {
      selectedKbId.value = knowledgeBases.value[0].id
      loadDocuments()
    }
  } catch (error: any) {
    ElMessage.error(error.message || '获取知识库列表失败')
  }
})

// 加载文档列表
const loadDocuments = async () => {
  if (!selectedKbId.value) return
  
  loading.value = true
  try {
    documents.value = await documentApi.list(selectedKbId.value)
  } catch (error: any) {
    ElMessage.error(error.message || '获取文档列表失败')
  } finally {
    loading.value = false
  }
}

// 知识库切换
const handleKbChange = (kbId: string) => {
  selectedKbId.value = kbId
  loadDocuments()
}

// 文件选择
const handleFileChange = (file: any, files: any[]) => {
  fileList.value = files
}

// 上传文件
const uploadFiles = async () => {
  if (!selectedKbId.value) {
    ElMessage.warning('请先选择知识库')
    return
  }

  if (fileList.value.length === 0) {
    ElMessage.warning('请选择要上传的文件')
    return
  }

  uploading.value = true
  let successCount = 0
  let failCount = 0

  for (const file of fileList.value) {
    try {
      await documentApi.upload(selectedKbId.value, file.raw)
      successCount++
    } catch (error: any) {
      failCount++
      console.error(`上传失败: ${file.name}`, error)
    }
  }

  uploading.value = false
  showUploadDialog.value = false
  fileList.value = []
  
  if (successCount > 0) {
    ElMessage.success(`上传成功 ${successCount} 个文件`)
    loadDocuments()
  }
  if (failCount > 0) {
    ElMessage.error(`上传失败 ${failCount} 个文件`)
  }
}

// 查看切片
const viewChunks = async (doc: any) => {
  currentDoc.value = doc
  showChunksDialog.value = true
  chunksLoading.value = true
  chunks.value = []

  try {
    chunks.value = await documentApi.getChunks(doc.id)
  } catch (error: any) {
    ElMessage.error(error.message || '获取切片失败')
  } finally {
    chunksLoading.value = false
  }
}

// 删除文档
const deleteDoc = async (doc: any) => {
  try {
    await ElMessageBox.confirm(
      `确定要删除文档「${doc.fileName}」吗？`,
      '删除确认',
      { confirmButtonText: '确定', cancelButtonText: '取消', type: 'warning' }
    )
    
    await documentApi.delete(doc.id)
    ElMessage.success('删除成功')
    loadDocuments()
  } catch (error: any) {
    if (error !== 'cancel') {
      ElMessage.error(error.message || '删除失败')
    }
  }
}

// 批量选择
const handleSelectionChange = (selection: any[]) => {
  selectedDocs.value = selection
}

// 批量删除
const batchDelete = async () => {
  try {
    await ElMessageBox.confirm(
      `确定要删除选中的 ${selectedDocs.value.length} 个文档吗？`,
      '批量删除确认',
      { confirmButtonText: '确定', cancelButtonText: '取消', type: 'warning' }
    )
    
    await documentApi.batchDelete(selectedDocs.value.map((d: any) => d.id))
    ElMessage.success('批量删除成功')
    selectedDocs.value = []
    loadDocuments()
  } catch (error: any) {
    if (error !== 'cancel') {
      ElMessage.error(error.message || '批量删除失败')
    }
  }
}

// 工具函数
const formatFileSize = (bytes: number | null) => {
  if (!bytes) return '-'
  if (bytes < 1024) return bytes + ' B'
  if (bytes < 1024 * 1024) return (bytes / 1024).toFixed(1) + ' KB'
  return (bytes / 1024 / 1024).toFixed(1) + ' MB'
}

const formatDate = (dateStr: string) => {
  if (!dateStr) return '-'
  return new Date(dateStr).toLocaleString('zh-CN')
}

const getStatusType = (status: string) => {
  const map: Record<string, string> = {
    COMPLETED: 'success',
    PROCESSING: 'warning',
    FAILED: 'danger',
    PENDING: 'info'
  }
  return map[status] || 'info'
}

const getStatusText = (status: string) => {
  const map: Record<string, string> = {
    COMPLETED: '已完成',
    PROCESSING: '处理中',
    FAILED: '失败',
    PENDING: '等待中'
  }
  return map[status] || status
}
</script>

<style scoped>
.documents-page {
  max-width: 1200px;
  margin: 0 auto;
}

.kb-selector {
  display: flex;
  align-items: center;
  gap: 16px;
  margin-bottom: 24px;
}

.doc-list-card .card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.doc-count {
  color: #909399;
  font-size: 14px;
}

.file-name {
  display: flex;
  align-items: center;
  gap: 8px;
}

.batch-actions {
  margin-top: 16px;
  padding-top: 16px;
  border-top: 1px solid #eee;
}

.chunks-list {
  max-height: 500px;
  overflow-y: auto;
}

.chunk-item {
  margin-bottom: 16px;
  padding: 12px;
  background: #f5f7fa;
  border-radius: 4px;
}

.chunk-header {
  margin-bottom: 8px;
}

.chunk-index {
  font-weight: 500;
  color: #409eff;
}

.chunk-content {
  font-size: 13px;
  line-height: 1.6;
  color: #606266;
  white-space: pre-wrap;
  word-break: break-all;
}
</style>