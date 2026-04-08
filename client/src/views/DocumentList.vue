<template>
  <div class="document-list">
    <!-- 返回按钮 -->
    <div class="page-header">
      <el-button text @click="router.push('/knowledge')">
        <el-icon><ArrowLeft /></el-icon> 返回知识库列表
      </el-button>
      <div class="kb-title" v-if="kb">
        <el-icon><Folder /></el-icon>
        <span>{{ kb.name }}</span>
        <el-tag size="small" type="info">{{ docStore.documents.length }} 个文档</el-tag>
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
        :auto-upload="false"
        :on-change="handleFileChange"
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
        <el-button @click="fileList = []" :disabled="uploading">清空</el-button>
        <el-button type="primary" @click="uploadFiles" :loading="uploading">
          {{ uploading ? '上传中...' : `上传 ${fileList.length} 个文件` }}
        </el-button>
      </div>
    </el-card>

    <!-- 文档列表 -->
    <el-card class="document-card">
      <template #header>
        <div class="card-header">
          <span>文档列表</span>
          <el-button type="danger" size="small"
            :disabled="selectedDocs.length === 0" @click="batchDelete">
            批量删除 ({{ selectedDocs.length }})
          </el-button>
        </div>
      </template>

      <el-table :data="docStore.documents" style="width: 100%"
        v-loading="docStore.loading" @selection-change="handleSelectionChange">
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
        <el-table-column prop="chunkCount" label="切片数" width="90" align="center">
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
        <el-table-column label="操作" width="180" fixed="right">
          <template #default="{ row }">
            <el-button type="primary" size="small" text @click="viewChunks(row)"
              v-if="row.status === 'COMPLETED'">预览切片</el-button>
            <el-button type="danger" size="small" text @click="deleteDoc(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>

      <el-empty v-if="!docStore.loading && docStore.documents.length === 0"
        description="暂无文档，请上传文件" />
    </el-card>

    <!-- 切片预览对话框 -->
    <el-dialog v-model="showChunksDialog" title="文档切片预览" width="800px">
      <div v-if="selectedDoc" class="chunks-preview">
        <div class="chunks-header">
          <el-tag>{{ selectedDoc.fileName }}</el-tag>
          <el-tag type="info">{{ chunks.length }} 个切片</el-tag>
        </div>
        <el-scrollbar height="500px">
          <div v-for="(chunk, idx) in chunks" :key="idx" class="chunk-item">
            <div class="chunk-index">切片 {{ idx + 1 }}</div>
            <div class="chunk-content">{{ chunk.content }}</div>
          </div>
        </el-scrollbar>
      </div>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onUnmounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { documentApi, knowledgeApi } from '@/api'
import { useDocumentStore } from '@/stores'

const route = useRoute()
const router = useRouter()
const docStore = useDocumentStore()

// State
const kb = ref<any>(null)
const fileList = ref<any[]>([])
const selectedDocs = ref<any[]>([])
const uploading = ref(false)
const showChunksDialog = ref(false)
const selectedDoc = ref<any>(null)
const chunks = ref<any[]>([])

// Computed
const kbId = computed(() => route.query.kbId as string)

// Load
async function loadDocuments() {
  if (!kbId.value) return
  try {
    await docStore.fetchDocuments(kbId.value)
    kb.value = await knowledgeApi.getById(kbId.value)
    startPolling()
  } catch (e: any) {
    ElMessage.error('加载失败: ' + e.message)
  }
}

// Polling
let pollTimer: ReturnType<typeof setInterval> | null = null
function startPolling() {
  if (pollTimer) clearInterval(pollTimer)
  pollTimer = setInterval(async () => {
    const hasProcessing = docStore.documents.some((d: any) =>
      d.status === 'PROCESSING' || d.status === 'PENDING')
    if (hasProcessing) {
      await docStore.fetchDocuments(kbId.value)
    } else if (pollTimer) {
      clearInterval(pollTimer)
      pollTimer = null
    }
  }, 3000)
}

onUnmounted(() => {
  if (pollTimer) clearInterval(pollTimer)
})

// Upload
function handleFileChange(file: any) {
  const exists = fileList.value.some(f => f.name === file.name)
  if (!exists) fileList.value.push(file)
}

async function uploadFiles() {
  if (!kbId.value || fileList.value.length === 0) return
  uploading.value = true
  let success = 0
  let failed = 0
  for (const file of fileList.value) {
    try {
      await docStore.uploadDocument(kbId.value, file.raw)
      success++
    } catch {
      failed++
    }
  }
  uploading.value = false
  if (failed === 0) {
    ElMessage.success(`上传成功：${success} 个文件`)
  } else {
    ElMessage.warning(`成功：${success}，失败：${failed} 个文件`)
  }
  fileList.value = []
  await docStore.fetchDocuments(kbId.value)
}

// Selection
function handleSelectionChange(selection: any[]) {
  selectedDocs.value = selection
}

// Actions
async function deleteDoc(doc: any) {
  try {
    await ElMessageBox.confirm(`确定删除文档「${doc.fileName}」吗？`, '确认', { type: 'warning' })
    await docStore.deleteDocument(doc.id)
    ElMessage.success('删除成功')
  } catch (e: any) { if (e !== 'cancel') ElMessage.error(e.message) }
}

async function batchDelete() {
  try {
    await ElMessageBox.confirm(`确定删除选中的 ${selectedDocs.value.length} 个文档吗？`, '批量删除', { type: 'warning' })
    for (const doc of selectedDocs.value) {
      await docStore.deleteDocument(doc.id)
    }
    ElMessage.success('批量删除成功')
    selectedDocs.value = []
  } catch (e: any) { if (e !== 'cancel') ElMessage.error(e.message) }
}

async function viewChunks(doc: any) {
  selectedDoc.value = doc
  try {
    chunks.value = await documentApi.getChunks(doc.id)
    showChunksDialog.value = true
  } catch (e: any) { ElMessage.error(e.message) }
}

// Utils
function formatFileSize(bytes: number) {
  if (!bytes) return '0 B'
  const k = 1024
  const sizes = ['B', 'KB', 'MB', 'GB']
  const i = Math.floor(Math.log(bytes) / Math.log(k))
  return parseFloat((bytes / Math.pow(k, i)).toFixed(1)) + ' ' + sizes[i]
}

function formatTime(iso: string) {
  return iso ? new Date(iso).toLocaleString('zh-CN') : ''
}

function getStatusType(s: string) {
  return { COMPLETED: 'success', PROCESSING: 'warning', FAILED: 'danger', PENDING: 'info' }[s] || 'info'
}

function getStatusText(s: string) {
  return { COMPLETED: '已完成', PROCESSING: '处理中', FAILED: '失败', PENDING: '等待中' }[s] || s
}

// Init
if (kbId.value) loadDocuments()
else ElMessage.warning('未指定知识库ID')
</script>

<style scoped>
.page-header {
  display: flex;
  align-items: center;
  gap: 16px;
  margin-bottom: 16px;
}
.kb-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 16px;
  font-weight: 500;
}
.file-name {
  display: flex;
  align-items: center;
  gap: 6px;
}
.processing { color: #e6a23c; }
.failed { color: #f56c6c; }
.pending { color: #909399; }
.upload-actions {
  display: flex;
  gap: 8px;
  margin-top: 12px;
}
.chunks-header {
  display: flex;
  gap: 8px;
  margin-bottom: 12px;
}
.chunk-item {
  margin-bottom: 12px;
  padding: 8px;
  background: #f5f7fa;
  border-radius: 4px;
}
.chunk-index {
  font-size: 12px;
  color: #409eff;
  font-weight: 600;
  margin-bottom: 4px;
}
.chunk-content {
  font-size: 13px;
  color: #606266;
  line-height: 1.6;
  white-space: pre-wrap;
  max-height: 80px;
  overflow: hidden;
}
</style>
