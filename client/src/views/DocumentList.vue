<template>
  <div class="document-list">
    <!-- 返回按钮 -->
    <div class="page-header">
      <el-button text @click="goBack">
        <el-icon><ArrowLeft /></el-icon>
        返回知识库列表
      </el-button>
      <div class="kb-title" v-if="knowledgeBase">
        <el-icon><Folder /></el-icon>
        <span>{{ knowledgeBase.name }}</span>
        <el-tag size="small" type="info">{{ documents.length }} 个文档</el-tag>
      </div>
    </div>
    
    <!-- 上传区域 -->
    <el-card class="upload-card">
      <template #header>
        <div class="card-header">
          <span>上传文档</span>
        </div>
      </template>
      
      <el-upload
        class="upload-area"
        drag
        multiple
        :action="uploadUrl"
        :headers="uploadHeaders"
        :auto-upload="false"
        :on-change="handleFileChange"
        :on-success="handleUploadSuccess"
        :on-error="handleUploadError"
        :before-upload="beforeUpload"
        :file-list="fileList"
        :disabled="uploading"
      >
        <el-icon class="el-icon--upload"><UploadFilled /></el-icon>
        <div class="el-upload__text">
          拖拽文件到此处，或<em>点击上传</em>
        </div>
        <template #tip>
          <div class="el-upload__tip">
            支持 PDF、Word、Excel、Markdown、TXT 等格式，单文件最大 100MB
          </div>
        </template>
      </el-upload>
      
      <div class="upload-actions" v-if="fileList.length > 0">
        <el-button @click="clearFiles" :disabled="uploading">清空</el-button>
        <el-button 
          type="primary" 
          @click="uploadFiles" 
          :loading="uploading"
          :disabled="!canUpload"
        >
          {{ uploading ? '上传中...' : `上传 ${fileList.length} 个文件` }}
        </el-button>
      </div>
    </el-card>
    
    <!-- 文档列表 -->
    <el-card class="document-card">
      <template #header>
        <div class="card-header">
          <span>文档列表</span>
          <el-button 
            type="danger" 
            size="small" 
            :disabled="selectedDocs.length === 0"
            @click="batchDelete"
          >
            批量删除 ({{ selectedDocs.length }})
          </el-button>
        </div>
      </template>
      
      <el-table 
        :data="documents" 
        style="width: 100%"
        v-loading="loading"
        @selection-change="handleSelectionChange"
      >
        <el-table-column type="selection" width="50" />
        <el-table-column prop="fileName" label="文件名" min-width="200">
          <template #default="{ row }">
            <div class="file-name">
              <el-icon :size="20"><Document /></el-icon>
              <span>{{ row.fileName }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="fileType" label="类型" width="80">
          <template #default="{ row }">
            <el-tag size="small">{{ row.fileType?.toUpperCase() }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="fileSize" label="大小" width="100">
          <template #default="{ row }">
            {{ formatFileSize(row.fileSize) }}
          </template>
        </el-table-column>
        <el-table-column prop="chunkCount" label="切片数" width="80">
          <template #default="{ row }">
            <span v-if="row.status === 'COMPLETED'">{{ row.chunkCount }}</span>
            <span v-else-if="row.status === 'PROCESSING'" class="processing">处理中...</span>
            <span v-else-if="row.status === 'FAILED'" class="failed">失败</span>
            <span v-else class="pending">等待中</span>
          </template>
        </el-table-column>
        <el-table-column prop="status" label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="getStatusType(row.status)" size="small">
              {{ getStatusText(row.status) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="createdAt" label="上传时间" width="160">
          <template #default="{ row }">
            {{ formatTime(row.createdAt) }}
          </template>
        </el-table-column>
        <el-table-column label="操作" width="120" fixed="right">
          <template #default="{ row }">
            <el-button 
              type="primary" 
              size="small" 
              text
              @click="viewChunks(row)"
              v-if="row.status === 'COMPLETED'"
            >
              预览切片
            </el-button>
            <el-button 
              type="danger" 
              size="small" 
              text
              @click="deleteDocument(row)"
            >
              删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>
      
      <!-- 空状态 -->
      <el-empty 
        v-if="!loading && documents.length === 0" 
        description="暂无文档，请上传文件"
      />
    </el-card>
    
    <!-- 切片预览对话框 -->
    <el-dialog 
      v-model="showChunksDialog" 
      title="文档切片预览" 
      width="800px"
    >
      <div v-if="selectedDocument" class="chunks-preview">
        <div class="chunks-header">
          <el-tag>{{ selectedDocument.fileName }}</el-tag>
          <el-tag type="info">{{ chunks.length }} 个切片</el-tag>
        </div>
        <el-scrollbar height="500px">
          <div 
            v-for="(chunk, index) in chunks" 
            :key="index" 
            class="chunk-item"
          >
            <div class="chunk-index">切片 {{ index + 1 }}</div>
            <div class="chunk-content">{{ chunk.content }}</div>
          </div>
        </el-scrollbar>
      </div>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted, onUnmounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { documentApi, knowledgeApi } from '@/api'
import type { UploadFile } from 'element-plus'

const route = useRoute()
const router = useRouter()

// State
const loading = ref(false)
const uploading = ref(false)
const documents = ref<any[]>([])
const knowledgeBase = ref<any>(null)
const fileList = ref<UploadFile[]>([])
const selectedDocs = ref<any[]>([])
const showChunksDialog = ref(false)
const selectedDocument = ref<any>(null)
const chunks = ref<any[]>([])

// 计算属性
const kbId = computed(() => route.query.kbId as string)

const uploadUrl = computed(() => 
  `/api/documents/upload?knowledgeBaseId=${kbId.value}`
)

const uploadHeaders = computed(() => ({}))

const canUpload = computed(() => 
  fileList.value.some(f => f.status !== 'success') && !uploading.value
)

// 方法
const loadDocuments = async () => {
  if (!kbId.value) return
  
  loading.value = true
  try {
    const [docsRes, kbRes] = await Promise.all([
      documentApi.getByKnowledgeBase(kbId.value),
      knowledgeApi.getById(kbId.value)
    ])
    documents.value = docsRes
    knowledgeBase.value = kbRes
    
    // 轮询更新处理状态
    startPolling()
  } catch (error: any) {
    ElMessage.error('加载文档失败: ' + error.message)
  } finally {
    loading.value = false
  }
}

let pollTimer: number | null = null

const startPolling = () => {
  if (pollTimer) clearInterval(pollTimer)
  
  pollTimer = window.setInterval(() => {
    const hasProcessing = documents.value.some(d => d.status === 'PROCESSING' || d.status === 'PENDING')
    if (hasProcessing) {
      documentApi.getByKnowledgeBase(kbId.value).then((docs: any[]) => {
        documents.value = docs
      })
    } else if (pollTimer) {
      clearInterval(pollTimer)
      pollTimer = null
    }
  }, 3000) // 每3秒检查一次
}

onUnmounted(() => {
  if (pollTimer) {
    clearInterval(pollTimer)
    pollTimer = null
  }
})

const handleFileChange = (file: UploadFile) => {
  const exists = fileList.value.some(f => f.name === file.name)
  if (!exists) {
    fileList.value.push(file)
  }
}

const clearFiles = () => {
  fileList.value = []
}

const uploadFiles = async () => {
  if (!kbId.value || fileList.value.length === 0) return
  
  uploading.value = true
  
  for (const file of fileList.value) {
    if (file.raw) {
      try {
        await documentApi.upload(kbId.value, file.raw)
        ElMessage.success(`${file.name} 上传成功`)
      } catch (error: any) {
        ElMessage.error(`${file.name} 上传失败: ${error.message}`)
      }
    }
  }
  
  uploading.value = false
  fileList.value = []
  await loadDocuments()
}

const beforeUpload = (file: File) => {
  const maxSize = 100 * 1024 * 1024
  if (file.size > maxSize) {
    ElMessage.error('文件大小不能超过100MB')
    return false
  }
  const allowedTypes = ['pdf', 'doc', 'docx', 'xls', 'xlsx', 'txt', 'md', 'html']
  const ext = file.name.split('.').pop()?.toLowerCase()
  if (!ext || !allowedTypes.includes(ext)) {
    ElMessage.error('不支持的文件类型')
    return false
  }
  return true
}

const handleUploadSuccess = (response: any) => {
  ElMessage.success('上传成功')
}

const handleUploadError = (error: any) => {
  ElMessage.error('上传失败: ' + error.message)
}

const handleSelectionChange = (selection: any[]) => {
  selectedDocs.value = selection
}

const deleteDocument = async (doc: any) => {
  try {
    await ElMessageBox.confirm(
      `确定删除文档「${doc.fileName}」吗？`,
      '删除确认',
      { type: 'warning' }
    )
    
    await documentApi.delete(doc.id)
    ElMessage.success('删除成功')
    await loadDocuments()
  } catch (error: any) {
    if (error !== 'cancel') {
      ElMessage.error(error.message || '删除失败')
    }
  }
}

const batchDelete = async () => {
  try {
    await ElMessageBox.confirm(
      `确定删除选中的 ${selectedDocs.value.length} 个文档吗？`,
      '批量删除',
      { type: 'warning' }
    )
    
    for (const doc of selectedDocs.value) {
      await documentApi.delete(doc.id)
    }
    
    ElMessage.success('批量删除成功')
    selectedDocs.value = []
    await loadDocuments()
  } catch (error: any) {
    if (error !== 'cancel') {
      ElMessage.error(error.message || '删除失败')
    }
  }
}

const viewChunks = async (doc: any) => {
  try {
    selectedDocument.value = doc
    chunks.value = await documentApi.getChunks(doc.id)
    showChunksDialog.value = true
  } catch (error: any) {
    ElMessage.error('获取切片失败: ' + error.message)
  }
}

const goBack = () => {
  router.push('/knowledge')
}

// 工具函数
const formatFileSize = (bytes: number) => {
  if (!bytes) return '0 B'
  const units = ['B', 'KB', 'MB', 'GB']
  let i = 0
  while (bytes >= 1024 && i < units.length - 1) {
    bytes /= 1024
    i++
  }
  return `${bytes.toFixed(2)} ${units[i]}`
}

const getStatusType = (status: string) => {
  const types: Record<string, string> = {
    'PENDING': 'info',
    'PROCESSING': 'warning',
    'COMPLETED': 'success',
    'FAILED': 'danger'
  }
  return types[status] || 'info'
}

const getStatusText = (status: string) => {
  const texts: Record<string, string> = {
    'PENDING': '等待中',
    'PROCESSING': '处理中',
    'COMPLETED': '已完成',
    'FAILED': '失败'
  }
  return texts[status] || status
}

const formatTime = (time: string) => {
  if (!time) return ''
  return new Date(time).toLocaleString('zh-CN')
}

onMounted(() => {
  if (kbId.value) {
    loadDocuments()
  } else {
    ElMessage.error('缺少知识库ID')
    router.push('/knowledge')
  }
})
</script>

<style scoped>
.document-list {
  min-height: calc(100vh - 150px);
}

.page-header {
  display: flex;
  align-items: center;
  gap: 20px;
  margin-bottom: 20px;
}

.kb-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 18px;
  font-weight: 500;
}

.upload-card {
  margin-bottom: 20px;
}

.upload-actions {
  margin-top: 16px;
  display: flex;
  justify-content: flex-end;
  gap: 12px;
}

.document-card .card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.file-name {
  display: flex;
  align-items: center;
  gap: 8px;
}

.processing {
  color: #e6a23c;
}

.failed {
  color: #f56c6c;
}

.pending {
  color: #909399;
}

.chunks-preview {
  padding: 0 10px;
}

.chunks-header {
  display: flex;
  gap: 12px;
  margin-bottom: 16px;
}

.chunk-item {
  padding: 12px;
  margin-bottom: 12px;
  background: #f5f7fa;
  border-radius: 4px;
}

.chunk-index {
  font-weight: 500;
  color: #409eff;
  margin-bottom: 8px;
}

.chunk-content {
  font-size: 14px;
  line-height: 1.6;
  color: #606266;
  white-space: pre-wrap;
  word-break: break-all;
  max-height: 200px;
  overflow-y: auto;
}
</style>