<template>
  <div class="document-list">
    <!-- 返回按钮 -->
    <div class="page-header">
      <el-button text @click="router.push('/knowledge')">
        <el-icon><ArrowLeft /></el-icon> 返回知识库列表
      </el-button>
      <div class="kb-title" v-if="selectedKbName">
        <el-icon><Folder /></el-icon>
        <span>{{ selectedKbName }}</span>
      </div>
    </div>

    <!-- 统计卡片 -->
    <el-row :gutter="16" class="stats-row" v-if="selectedKbId">
      <el-col :span="6">
        <el-card shadow="hover" class="stat-card">
          <div class="stat-icon doc-icon">
            <el-icon><Document /></el-icon>
          </div>
          <div class="stat-content">
            <div class="stat-value">{{ stats.documentCount }}</div>
            <div class="stat-label">文档总数</div>
          </div>
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card shadow="hover" class="stat-card">
          <div class="stat-icon chunk-icon">
            <el-icon><Grid /></el-icon>
          </div>
          <div class="stat-content">
            <div class="stat-value">{{ stats.chunkCount }}</div>
            <div class="stat-label">切片总数</div>
          </div>
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card shadow="hover" class="stat-card">
          <div class="stat-icon success-icon">
            <el-icon><CircleCheck /></el-icon>
          </div>
          <div class="stat-content">
            <div class="stat-value">{{ stats.completedCount }}</div>
            <div class="stat-label">已完成</div>
          </div>
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card shadow="hover" class="stat-card">
          <div class="stat-icon processing-icon">
            <el-icon><Loading /></el-icon>
          </div>
          <div class="stat-content">
            <div class="stat-value">{{ stats.processingCount }}</div>
            <div class="stat-label">处理中</div>
          </div>
        </el-card>
      </el-col>
    </el-row>

    <!-- 筛选和搜索 -->
    <el-card class="filter-card" v-if="selectedKbId">
      <div class="filter-bar">
        <!-- 文件类型筛选 -->
        <el-radio-group v-model="filterType" @change="handleFilterChange">
          <el-radio-button value="">全部</el-radio-button>
          <el-radio-button value="PDF">PDF</el-radio-button>
          <el-radio-button value="WORD">Word</el-radio-button>
          <el-radio-button value="EXCEL">Excel</el-radio-button>
          <el-radio-button value="MARKDOWN">Markdown</el-radio-button>
          <el-radio-button value="TXT">TXT</el-radio-button>
        </el-radio-group>

        <!-- 搜索框 -->
        <el-input
          v-model="searchText"
          placeholder="搜索文档..."
          clearable
          @input="handleSearch"
          style="width: 240px; margin-left: auto"
        >
          <template #prefix>
            <el-icon><Search /></el-icon>
          </template>
        </el-input>
      </div>
    </el-card>

    <!-- 操作栏 -->
    <div class="action-bar" v-if="selectedKbId">
      <el-button 
        type="primary" 
        @click="showUploadDialog = true"
      >
        <el-icon><Upload /></el-icon>
        上传文档
      </el-button>
      <el-button 
        v-if="selectedDocs.length > 0" 
        type="danger" 
        @click="batchDelete"
      >
        <el-icon><Delete /></el-icon>
        批量删除 ({{ selectedDocs.length }})
      </el-button>
    </div>

    <!-- 文档列表 -->
    <el-card v-if="selectedKbId" class="doc-list-card">
      <el-table 
        :data="filteredDocuments" 
        v-loading="loading"
        @selection-change="handleSelectionChange"
        style="width: 100%"
      >
        <el-table-column type="selection" width="40" />
        
        <el-table-column label="文件名" min-width="250">
          <template #default="{ row }">
            <div class="file-name" @click="previewDoc(row)">
              <el-icon class="file-icon" :class="getFileIconClass(row.fileType)">
                <Document />
              </el-icon>
              <span class="file-name-text">{{ row.fileName }}</span>
            </div>
          </template>
        </el-table-column>

        <el-table-column prop="fileType" label="类型" width="90">
          <template #default="{ row }">
            <el-tag size="small" :type="getFileTypeTag(row.fileType)">
              {{ row.fileType || '-' }}
            </el-tag>
          </template>
        </el-table-column>

        <el-table-column prop="fileSize" label="大小" width="100">
          <template #default="{ row }">
            {{ formatFileSize(row.fileSize) }}
          </template>
        </el-table-column>

        <el-table-column prop="chunkCount" label="切片" width="80">
          <template #default="{ row }">
            {{ row.chunkCount || 0 }}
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

        <el-table-column prop="createdAt" label="上传时间" width="170">
          <template #default="{ row }">
            {{ formatDate(row.createdAt) }}
          </template>
        </el-table-column>

        <el-table-column label="操作" width="180" fixed="right">
          <template #default="{ row }">
            <el-button 
              type="primary" 
              size="small" 
              text
              @click="previewDoc(row)"
            >
              预览
            </el-button>
            <el-button 
              type="info" 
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

      <!-- 空状态 -->
      <el-empty 
        v-if="filteredDocuments.length === 0 && !loading"
        :description="searchText ? '没有找到匹配的文档' : '暂无文档'"
      >
        <el-button type="primary" @click="showUploadDialog = true">
          上传第一个文档
        </el-button>
      </el-empty>
    </el-card>

    <!-- 空知识库选择 -->
    <el-empty 
      v-else-if="!loading && !selectedKbId"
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
      :close-on-click-modal="false"
    >
      <el-alert
        title="支持格式"
        type="info"
        :closable="false"
        style="margin-bottom: 16px"
      >
        PDF、Word、Excel、Markdown、TXT，单文件最大 100MB
      </el-alert>
      
      <el-upload
        class="upload-dialog"
        drag
        multiple
        :auto-upload="false"
        :on-change="handleFileChange"
        :file-list="fileList"
        :limit="10"
        accept=".pdf,.doc,.docx,.xls,.xlsx,.md,.txt"
      >
        <el-icon class="el-icon--upload"><UploadFilled /></el-icon>
        <div class="el-upload__text">
          拖拽文件到此处，或<em>点击上传</em>
        </div>
      </el-upload>
      
      <template #footer>
        <el-button @click="showUploadDialog = false">取消</el-button>
        <el-button 
          type="primary" 
          @click="uploadFiles" 
          :loading="uploading"
          :disabled="fileList.length === 0"
        >
          上传 ({{ fileList.length }})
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
            <el-tag size="small" type="info">{{ chunk.tokenCount || '-' }} tokens</el-tag>
          </div>
          <div class="chunk-content">{{ chunk.content }}</div>
        </div>
      </div>
    </el-dialog>

    <!-- 文档预览抽屉 -->
    <el-drawer
      v-model="showPreviewDrawer"
      :title="previewDocData?.fileName || '文档预览'"
      size="60%"
      direction="rtl"
    >
      <div v-if="previewLoading" v-loading="true" style="height: 200px"></div>
      <el-empty v-else-if="!previewContent" description="无法预览此文件" />
      <div v-else class="preview-content">
        <pre>{{ previewContent }}</pre>
      </div>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted, watch } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { 
  UploadFilled, Document, Upload, Delete, Search, 
  ArrowLeft, Folder, Grid, CircleCheck, Loading 
} from '@element-plus/icons-vue'
import { knowledgeApi, documentApi } from '../api'

const router = useRouter()
const route = useRoute()

// State
const selectedKbId = ref<string>('')
const selectedKbName = ref<string>('')
const documents = ref<any[]>([])
const loading = ref(false)

// 筛选和搜索
const filterType = ref('')
const searchText = ref('')

// 统计
const stats = ref({
  documentCount: 0,
  chunkCount: 0,
  completedCount: 0,
  processingCount: 0
})

// 批量选择
const selectedDocs = ref<any[]>([])

// 上传相关
const showUploadDialog = ref(false)
const fileList = ref<any[]>([])
const uploading = ref(false)

// 切片查看
const showChunksDialog = ref(false)
const currentDoc = ref<any>(null)
const chunks = ref<any[]>([])
const chunksLoading = ref(false)

// 预览
const showPreviewDrawer = ref(false)
const previewDocData = ref<any>(null)
const previewContent = ref<string>('')
const previewLoading = ref(false)

// 过滤后的文档列表
const filteredDocuments = computed(() => {
  let result = documents.value
  
  // 按类型筛选
  if (filterType.value) {
    result = result.filter(doc => doc.fileType === filterType.value)
  }
  
  // 按搜索文本筛选
  if (searchText.value) {
    const keyword = searchText.value.toLowerCase()
    result = result.filter(doc => 
      doc.fileName?.toLowerCase().includes(keyword)
    )
  }
  
  return result
})

// 获取知识库信息 + 加载文档列表
onMounted(async () => {
  // 优先从路由参数获取
  let kbId = route.params.id as string
  
  // 其次从 query 参数获取
  if (!kbId) {
    kbId = route.query.kbId as string
  }
  
  if (kbId) {
    selectedKbId.value = kbId
    // 获取知识库名称
    try {
      const kbList = await knowledgeApi.list()
      const kb = kbList.find((k: any) => k.id === kbId)
      if (kb) {
        selectedKbName.value = kb.name
      }
    } catch (error: any) {
      console.error('获取知识库信息失败', error)
    }
    // 加载文档
    loadDocuments()
    loadStats()
  }
  // 如果没有 kbId，显示知识库选择提示
})

// 选择知识库
const selectKnowledgeBase = (kb: any) => {
  selectedKbId.value = kb.id
  selectedKbName.value = kb.name
  loadDocuments()
  loadStats()
}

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

// 加载统计信息
const loadStats = async () => {
  if (!selectedKbId.value) return
  
  try {
    const docs = await documentApi.list(selectedKbId.value)
    stats.value = {
      documentCount: docs.length,
      chunkCount: docs.reduce((sum, doc) => sum + (doc.chunkCount || 0), 0),
      completedCount: docs.filter(d => d.status === 'COMPLETED').length,
      processingCount: docs.filter(d => d.status === 'PROCESSING' || d.status === 'PENDING').length
    }
  } catch (error: any) {
    console.error('获取统计失败', error)
  }
}

// 筛选变更
const handleFilterChange = () => {
  // 使用 computed 属性自动过滤
}

// 搜索
const handleSearch = () => {
  // 使用 computed 属性自动过滤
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
    loadStats()
  }
  if (failCount > 0) {
    ElMessage.error(`上传失败 ${failCount} 个文件`)
  }
}

// 预览文档
const previewDoc = async (doc: any) => {
  previewDocData.value = doc
  showPreviewDrawer.value = true
  previewLoading.value = true
  previewContent.value = ''

  try {
    // 调用预览接口
    const content = await documentApi.preview(doc.id)
    previewContent.value = content
  } catch (error: any) {
    ElMessage.error(error.message || '获取预览失败')
  } finally {
    previewLoading.value = false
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
    loadStats()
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
    loadStats()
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

const getFileTypeTag = (type: string) => {
  const map: Record<string, string> = {
    PDF: 'danger',
    WORD: 'primary',
    EXCEL: 'success',
    MARKDOWN: '',
    TXT: 'info'
  }
  return map[type] || 'info'
}

const getFileIconClass = (type: string) => {
  const map: Record<string, string> = {
    PDF: 'pdf-icon',
    WORD: 'word-icon',
    EXCEL: 'excel-icon',
    MARKDOWN: 'md-icon',
    TXT: 'txt-icon'
  }
  return map[type] || ''
}
</script>

<style scoped>
.document-list {
  max-width: 1400px;
  margin: 0 auto;
}

.page-header {
  display: flex;
  align-items: center;
  gap: 16px;
  margin-bottom: 20px;
}

.kb-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 18px;
  font-weight: 500;
}

/* 统计卡片 */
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
  border-radius: 8px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 24px;
}

.doc-icon {
  background: #e6f7ff;
  color: #1890ff;
}

.chunk-icon {
  background: #f6ffed;
  color: #52c41a;
}

.success-icon {
  background: #f6ffed;
  color: #52c41a;
}

.processing-icon {
  background: #fff7e6;
  color: #fa8c16;
}

.stat-content {
  flex: 1;
}

.stat-value {
  font-size: 24px;
  font-weight: 600;
  line-height: 1.2;
}

.stat-label {
  font-size: 13px;
  color: #909399;
  margin-top: 4px;
}

/* 筛选卡片 */
.filter-card {
  margin-bottom: 16px;
}

.filter-bar {
  display: flex;
  align-items: center;
  gap: 16px;
}

/* 操作栏 */
.action-bar {
  display: flex;
  gap: 12px;
  margin-bottom: 16px;
}

/* 文档列表 */
.doc-list-card .file-name {
  display: flex;
  align-items: center;
  gap: 8px;
  cursor: pointer;
}

.file-name-text {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.file-icon {
  font-size: 18px;
}

.pdf-icon { color: #ff4d4f; }
.word-icon { color: #1890ff; }
.excel-icon { color: #52c41a; }
.md-icon { color: #fa8c16; }
.txt-icon { color: #909399; }

/* 切片列表 */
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
  display: flex;
  justify-content: space-between;
  align-items: center;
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
  max-height: 200px;
  overflow-y: auto;
}

/* 预览内容 */
.preview-content {
  padding: 16px;
  background: #f5f7fa;
  border-radius: 4px;
  max-height: calc(100vh - 200px);
  overflow: auto;
}

.preview-content pre {
  margin: 0;
  white-space: pre-wrap;
  word-break: break-all;
  font-family: inherit;
  font-size: 13px;
  line-height: 1.6;
}
</style>