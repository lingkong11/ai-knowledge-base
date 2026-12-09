<template>
  <el-drawer
    v-model="visible"
    :title="documentTitle"
    size="60%"
    :destroy-on-close="true"
    class="document-preview-drawer"
  >
    <div class="preview-container">
      <!-- 加载状态 -->
      <el-skeleton v-if="loading" :rows="20" animated />
      
      <!-- 错误状态 -->
      <el-result
        v-else-if="error"
        icon="error"
        title="加载失败"
        :sub-title="error"
      >
        <template #extra>
          <el-button type="primary" @click="loadContent">重试</el-button>
        </template>
      </el-result>
      
      <!-- PDF 预览 -->
      <div v-else-if="isPdf" class="pdf-preview">
        <iframe
          v-if="pdfUrl"
          :src="pdfUrl"
          width="100%"
          height="100%"
          frameborder="0"
        />
        <div v-else class="no-preview">
          <el-icon :size="64"><Document /></el-icon>
          <p>PDF预览需要浏览器支持</p>
          <el-button type="primary" @click="downloadDocument">下载查看</el-button>
        </div>
      </div>
      
      <!-- Markdown 预览 -->
      <div v-else-if="isMarkdown" class="markdown-preview">
        <div class="markdown-body" v-html="renderedMarkdown" />
      </div>
      
      <!-- 文本预览 -->
      <div v-else-if="isText" class="text-preview">
        <pre class="text-content">{{ content }}</pre>
      </div>
      
      <!-- 不支持的格式 -->
      <div v-else class="unsupported-preview">
        <el-icon :size="64"><Document /></el-icon>
        <p>该文件格式暂不支持在线预览</p>
        <p class="file-type">{{ fileType }}</p>
        <el-button type="primary" @click="downloadDocument">下载查看</el-button>
      </div>
    </div>
    
    <!-- 底部操作栏 -->
    <template #footer>
      <div class="drawer-footer">
        <span class="file-info">
          <el-icon><Document /></el-icon>
          {{ formatFileSize(fileSize) }}
        </span>
        <el-button @click="visible = false">关闭</el-button>
        <el-button type="primary" @click="downloadDocument">
          <el-icon><Download /></el-icon>
          下载
        </el-button>
      </div>
    </template>
  </el-drawer>
</template>

<script setup lang="ts">
import { ref, computed, watch } from 'vue'
import { Document, Download } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { marked } from 'marked'
import DOMPurify from 'dompurify'
import { documentApi } from '@/api'

interface Props {
  modelValue: boolean
  documentId?: string
  documentTitle?: string
  fileType?: string
  fileSize?: number
}

const props = withDefaults(defineProps<Props>(), {
  modelValue: false,
  documentTitle: '文档预览',
  fileType: '',
  fileSize: 0
})

const emit = defineEmits<{
  (e: 'update:modelValue', value: boolean): void
}>()

// 状态
const visible = computed({
  get: () => props.modelValue,
  set: (val) => emit('update:modelValue', val)
})

const loading = ref(false)
const error = ref('')
const content = ref('')
const pdfUrl = ref('')

// 文件类型判断
const isPdf = computed(() => {
  const type = props.fileType?.toLowerCase() || ''
  return type === 'pdf' || type === 'application/pdf'
})

const isMarkdown = computed(() => {
  const type = props.fileType?.toLowerCase() || ''
  return type === 'md' || type === 'markdown' || type === 'text/markdown'
})

const isText = computed(() => {
  const type = props.fileType?.toLowerCase() || ''
  return ['txt', 'text', 'plain', 'json', 'xml', 'yaml', 'yml', 'csv', 'log', 'js', 'ts', 'java', 'py', 'html', 'css', 'sql']
    .includes(type) || type.startsWith('text/')
})

// Markdown 渲染
const renderedMarkdown = computed(() => {
  if (!content.value) return ''
  const html = marked(content.value, {
    breaks: true,
    gfm: true,
    async: false
  }) as string
  return DOMPurify.sanitize(html)
})

// 加载文档内容
const loadContent = async () => {
  if (!props.documentId) return
  
  loading.value = true
  error.value = ''
  content.value = ''
  pdfUrl.value = ''
  
  try {
    // 获取文档内容
    const response = await documentApi.getContent(props.documentId)
    
    if (isPdf.value) {
      // PDF 使用 Blob URL
      const blob = new Blob([response], { type: 'application/pdf' })
      pdfUrl.value = URL.createObjectURL(blob)
    } else {
      // 文本内容
      content.value = typeof response === 'string' ? response : JSON.stringify(response, null, 2)
    }
  } catch (err: any) {
    error.value = err.message || '加载文档内容失败'
    ElMessage.error(error.value)
  } finally {
    loading.value = false
  }
}

// 下载文档
const downloadDocument = () => {
  if (!props.documentId) return
  
  const link = document.createElement('a')
  link.href = `/api/documents/${props.documentId}/download`
  link.download = props.documentTitle || 'document'
  document.body.appendChild(link)
  link.click()
  document.body.removeChild(link)
}

// 格式化文件大小
const formatFileSize = (bytes: number): string => {
  if (bytes === 0) return '0 B'
  const k = 1024
  const sizes = ['B', 'KB', 'MB', 'GB']
  const i = Math.floor(Math.log(bytes) / Math.log(k))
  return parseFloat((bytes / Math.pow(k, i)).toFixed(2)) + ' ' + sizes[i]
}

// 监听显示状态
watch(() => props.modelValue, (val) => {
  if (val && props.documentId) {
    loadContent()
  }
})

// 清理 Blob URL
watch(() => pdfUrl.value, (newUrl, oldUrl) => {
  if (oldUrl && oldUrl.startsWith('blob:')) {
    URL.revokeObjectURL(oldUrl)
  }
})
</script>

<style scoped lang="scss">
.document-preview-drawer {
  :deep(.el-drawer__body) {
    padding: 0;
    overflow: hidden;
  }
}

.preview-container {
  height: 100%;
  padding: 20px;
  overflow: auto;
  background: #f5f7fa;
}

.pdf-preview {
  height: 100%;
  background: #fff;
  border-radius: 4px;
  overflow: hidden;
  
  iframe {
    height: calc(100vh - 200px);
  }
}

.markdown-preview {
  background: #fff;
  border-radius: 4px;
  padding: 24px;
  min-height: 100%;
  
  .markdown-body {
    :deep(h1) { font-size: 2em; border-bottom: 1px solid #eaecef; padding-bottom: 0.3em; }
    :deep(h2) { font-size: 1.5em; border-bottom: 1px solid #eaecef; padding-bottom: 0.3em; }
    :deep(h3) { font-size: 1.25em; }
    :deep(p) { margin: 0 0 16px; line-height: 1.6; }
    :deep(code) { background: #f6f8fa; padding: 2px 6px; border-radius: 3px; font-family: monospace; }
    :deep(pre) { background: #f6f8fa; padding: 16px; border-radius: 6px; overflow-x: auto; }
    :deep(blockquote) { border-left: 4px solid #dfe2e5; padding-left: 16px; margin: 0; color: #6a737d; }
    :deep(ul), :deep(ol) { padding-left: 2em; }
    :deep(table) { border-collapse: collapse; width: 100%; margin: 16px 0; }
    :deep(th), :deep(td) { border: 1px solid #dfe2e5; padding: 6px 13px; }
    :deep(th) { background: #f6f8fa; }
  }
}

.text-preview {
  background: #fff;
  border-radius: 4px;
  padding: 24px;
  min-height: 100%;
  
  .text-content {
    margin: 0;
    font-family: 'Consolas', 'Monaco', monospace;
    font-size: 14px;
    line-height: 1.6;
    white-space: pre-wrap;
    word-wrap: break-word;
  }
}

.no-preview,
.unsupported-preview {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  height: 100%;
  color: #909399;
  
  p {
    margin: 16px 0;
  }
  
  .file-type {
    font-size: 12px;
    color: #c0c4cc;
  }
}

.drawer-footer {
  display: flex;
  align-items: center;
  gap: 12px;
  
  .file-info {
    flex: 1;
    display: flex;
    align-items: center;
    gap: 4px;
    color: #909399;
    font-size: 14px;
  }
}
</style>
