<template>
  <div class="chat-view">
    <el-container>
      <!-- 会话列表 -->
      <el-aside width="280px" class="session-list">
        <div class="session-header">
          <span>对话列表</span>
          <el-button type="primary" size="small" @click="createNewSession" :loading="creating">
            <el-icon><Plus /></el-icon>
            新对话
          </el-button>
        </div>
        
        <!-- 知识库选择 -->
        <div class="kb-selector">
          <el-select
            v-model="selectedKbId"
            placeholder="选择知识库"
            @change="handleKbChange"
            style="width: 100%"
          >
            <el-option
              v-for="kb in knowledgeBases"
              :key="kb.id"
              :label="kb.name"
              :value="kb.id"
            />
          </el-select>
        </div>

        <!-- 多知识库模式开关 -->
        <div class="multi-kb-toggle">
          <el-switch
            v-model="isMultiKbMode"
            active-text="多知识库模式"
            @change="handleMultiKbModeChange"
          />
        </div>

        <!-- 多知识库选择 -->
        <div v-if="isMultiKbMode" class="multi-kb-selector">
          <el-select
            v-model="selectedKbIds"
            multiple
            collapse-tags
            collapse-tags-tooltip
            placeholder="选择多个知识库"
            style="width: 100%"
          >
            <el-option
              v-for="kb in knowledgeBases"
              :key="kb.id"
              :label="kb.name"
              :value="kb.id"
            />
          </el-select>
        </div>
        
        <!-- 会话列表 -->
        <div class="sessions">
          <div 
            v-for="session in sessions" 
            :key="session.id"
            class="session-item"
            :class="{ active: currentSession?.id === session.id }"
            @click="selectSession(session)"
          >
            <div class="session-info">
              <div class="session-title">{{ session.title || '新对话' }}</div>
              <div class="session-meta">
                <span>{{ session.messageCount }} 条消息</span>
              </div>
            </div>
            <div class="session-actions" @click.stop>
              <el-button 
                type="danger" 
                size="small" 
                text
                @click="deleteSession(session.id)"
              >
                <el-icon><Delete /></el-icon>
              </el-button>
            </div>
          </div>
          
          <el-empty 
            v-if="sessions.length === 0 && selectedKbId" 
            description="暂无对话"
            :image-size="80"
          />
        </div>
      </el-aside>
      
      <!-- 对话区域 -->
      <el-container>
        <el-main class="chat-main" ref="chatMainRef">
          <!-- 欢迎页面 -->
          <div v-if="!currentSession" class="welcome">
            <div v-if="isDemoMode" class="demo-badge">● 演示模式 · 回答为模拟内容</div>
            <el-icon :size="64"><ChatDotRound /></el-icon>
            <h2>欢迎使用AI知识库</h2>
            <p>请选择一个知识库，然后开始智能问答</p>
            <el-button type="primary" @click="createNewSession" v-if="selectedKbId">
              开始新对话
            </el-button>
          </div>
          
          <!-- 消息列表 -->
          <div v-else class="messages">
            <div 
              v-for="msg in messages" 
              :key="msg.id"
              class="message"
              :class="msg.role.toLowerCase()"
            >
              <div class="message-avatar">
                <el-avatar :size="36" :icon="msg.role === 'USER' ? 'User' : 'ChatDotRound'" />
              </div>
              <div class="message-content">
                <div class="message-text" v-html="renderMarkdown(msg.content)"></div>
                
                <!-- 来源引用 -->
                <div class="message-sources" v-if="msg.sources && showSources">
                  <div class="sources-title">
                    <el-icon><Link /></el-icon>
                    参考来源：
                  </div>
                  <div 
                    v-for="(source, idx) in parseSources(msg.sources)" 
                    :key="idx" 
                    class="source-item"
                  >
                    <span class="source-index">{{ idx + 1 }}.</span>
                    <span class="source-content">{{ source.content }}</span>
                  </div>
                </div>
              </div>
            </div>
            
            <!-- 加载中 -->
            <div v-if="loading" class="message loading">
              <div class="message-avatar">
                <el-avatar :size="36" :icon="ChatDotRound" />
              </div>
              <div class="message-content">
                <el-icon class="is-loading"><Loading /></el-icon>
                思考中...
              </div>
            </div>
          </div>
        </el-main>
        
        <!-- 输入区域 -->
        <el-footer height="100px" class="chat-input" v-if="currentSession">
          <div class="input-container">
            <el-input
              v-model="inputQuestion"
              type="textarea"
              :rows="2"
              placeholder="请输入您的问题，按Ctrl+Enter发送..."
              @keydown.enter.ctrl="sendQuestion"
              :disabled="loading"
            />
            <el-button
              v-if="loading"
              type="danger"
              plain
              @click="stopStream"
            >
              停止生成
            </el-button>
            <el-button
              v-else
              type="primary"
              @click="sendQuestion"
              :disabled="!inputQuestion.trim()"
            >
              <el-icon><Promotion /></el-icon>
              发送
            </el-button>
          </div>
          <div class="input-tip">
            <span>Ctrl + Enter 发送</span>
            <div class="input-actions">
              <el-checkbox v-model="showSources">显示参考来源</el-checkbox>
              <el-dropdown @command="handleExport" v-if="messages.length > 0">
                <el-button type="info" size="small" text>
                  <el-icon><Download /></el-icon>
                  导出
                </el-button>
                <template #dropdown>
                  <el-dropdown-menu>
                    <el-dropdown-item command="markdown">Markdown</el-dropdown-item>
                    <el-dropdown-item command="json">JSON</el-dropdown-item>
                    <el-dropdown-item command="csv">CSV</el-dropdown-item>
                  </el-dropdown-menu>
                </template>
              </el-dropdown>
            </div>
          </div>
        </el-footer>
      </el-container>
    </el-container>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, nextTick, onMounted, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { knowledgeApi, chatApi, exportApi, streamChat, modelConfigApi } from '@/api'
import { useUserStore } from '@/stores/user'
import { marked } from 'marked'
import { Loading, ChatDotRound } from '@element-plus/icons-vue'

const chatMainRef = ref<HTMLElement | null>(null)

// User Store
const userStore = useUserStore()

// State
const knowledgeBases = ref<any[]>([])
const selectedKbId = ref<string>('')
const selectedKbIds = ref<string[]>([])
const isMultiKbMode = ref(false)
const sessions = ref<any[]>([])
const currentSession = ref<any>(null)
const messages = ref<any[]>([])
const inputQuestion = ref('')
const loading = ref(false)
const creating = ref(false)
const showSources = ref(true)
const streamController = ref<AbortController | null>(null)
const isDemoMode = ref(false)

// 加载知识库列表
const loadKnowledgeBases = async () => {
  try {
    knowledgeBases.value = await knowledgeApi.list()
    if (knowledgeBases.value.length > 0 && !selectedKbId.value) {
      selectedKbId.value = knowledgeBases.value[0].id
      await loadSessions()
    }
  } catch (error: any) {
    console.error('加载知识库失败:', error)
  }
}

// 加载会话列表
const loadSessions = async () => {
  if (!selectedKbId.value) return
  
  try {
    sessions.value = await chatApi.getSessions(selectedKbId.value)
  } catch (error: any) {
    console.error('加载会话失败:', error)
  }
}

// 知识库变更
const handleKbChange = async () => {
  currentSession.value = null
  messages.value = []
  await loadSessions()
}

// 多知识库模式切换
const handleMultiKbModeChange = (val: boolean) => {
  if (val) {
    // 切换到多知识库模式，初始化选择
    if (selectedKbId.value) {
      selectedKbIds.value = [selectedKbId.value]
    }
    currentSession.value = null
    messages.value = []
    sessions.value = []
  } else {
    // 切换回单知识库模式
    selectedKbIds.value = []
    currentSession.value = null
    messages.value = []
    if (selectedKbId.value) {
      loadSessions()
    }
  }
}

// 创建新会话
const createNewSession = async () => {
  if (!selectedKbId.value) {
    ElMessage.warning('请先选择知识库')
    return
  }
  
  creating.value = true
  try {
    const session = await chatApi.createSession(
      selectedKbId.value, 
      `对话 ${new Date().toLocaleString('zh-CN', { month: 'numeric', day: 'numeric', hour: '2-digit', minute: '2-digit' })}`
    )
    
    sessions.value.unshift(session)
    currentSession.value = session
    messages.value = []
    
    // 滚动到底部
    scrollToBottom()
  } catch (error: any) {
    ElMessage.error(error.message || '创建会话失败')
  } finally {
    creating.value = false
  }
}

// 选择会话
const selectSession = async (session: any) => {
  if (loading.value) return
  
  loading.value = true
  currentSession.value = session
  
  try {
    const history = await chatApi.getSessionHistory(session.id)
    messages.value = history
    scrollToBottom()
  } catch (error: any) {
    ElMessage.error(error.message || '加载历史消息失败')
  } finally {
    loading.value = false
  }
}

// 发送问题（SSE 流式输出）
const sendQuestion = async () => {
  // 多知识库模式检查
  if (isMultiKbMode.value) {
    if (selectedKbIds.value.length === 0) {
      ElMessage.warning('请至少选择一个知识库')
      return
    }
    await sendMultiKbQuestion()
    return
  }

  // 单知识库模式检查
  if (!inputQuestion.value.trim() || !currentSession.value || loading.value) return

  const question = inputQuestion.value.trim()
  inputQuestion.value = ''

  // 添加用户消息
  messages.value.push({
    role: 'USER',
    content: question,
    createdAt: new Date().toISOString()
  })

  // 添加 AI 占位消息
  const aiMessage = {
    role: 'ASSISTANT',
    content: '',
    createdAt: new Date().toISOString(),
    sources: ''
  }
  messages.value.push(aiMessage)

  loading.value = true
  scrollToBottom()

  try {
    const controller = new AbortController()
    streamController.value = controller
    const response = await chatApi.streamQuery(currentSession.value.id, question, controller.signal)
    if (!response.ok) throw new Error(`请求失败: ${response.status}`)

    await streamChat(response, {
      onSources: ({ sources }) => { aiMessage.sources = JSON.stringify(sources) },
      onChunk: (text) => { aiMessage.content += text; scrollToBottom() },
      onError: (code, message) => { throw new Error(`${code}: ${message}`) }
    }, controller.signal)
  } catch (error: any) {
    ElMessage.error(error.message || '发送失败')
    messages.value.pop()
    inputQuestion.value = question
  } finally {
    loading.value = false
    streamController.value = null
  }
}

// 多知识库问答
const sendMultiKbQuestion = async () => {
  if (!inputQuestion.value.trim() || loading.value) return

  const question = inputQuestion.value.trim()
  inputQuestion.value = ''

  // 添加用户消息
  messages.value.push({
    role: 'USER',
    content: question,
    createdAt: new Date().toISOString()
  })

  // 添加 AI 占位消息
  const aiMessage = {
    role: 'ASSISTANT',
    content: '',
    createdAt: new Date().toISOString(),
    sources: ''
  }
  messages.value.push(aiMessage)

  loading.value = true
  scrollToBottom()

  try {
    const controller = new AbortController()
    streamController.value = controller
    const response = await chatApi.multiKbQuery(selectedKbIds.value, question, controller.signal)
    if (!response.ok) throw new Error(`请求失败: ${response.status}`)

    await streamChat(response, {
      onSources: ({ sources }) => { aiMessage.sources = JSON.stringify(sources) },
      onChunk: (text) => { aiMessage.content += text; scrollToBottom() },
      onError: (code, message) => { throw new Error(`${code}: ${message}`) }
    }, controller.signal)
  } catch (error: any) {
    ElMessage.error(error.message || '发送失败')
    messages.value.pop()
    inputQuestion.value = question
  } finally {
    loading.value = false
    streamController.value = null
  }
}

const stopStream = () => {
  streamController.value?.abort()
  streamController.value = null
  loading.value = false
}

// 删除会话
const deleteSession = async (sessionId: string) => {
  try {
    await ElMessageBox.confirm('确定删除该会话吗？', '提示', { type: 'warning' })

    await chatApi.deleteSession(sessionId)
    sessions.value = sessions.value.filter(s => s.id !== sessionId)

    if (currentSession.value?.id === sessionId) {
      currentSession.value = null
      messages.value = []
    }

    ElMessage.success('删除成功')
  } catch (error: any) {
    if (error !== 'cancel') {
      ElMessage.error(error.message || '删除失败')
    }
  }
}

// 导出会话
const handleExport = async (format: string) => {
  if (!currentSession.value) return

  try {
    await exportApi.exportSession(currentSession.value.id, format)
    ElMessage.success('导出成功')
  } catch (error: any) {
    ElMessage.error(error.message || '导出失败')
  }
}

// 滚动到底部
const scrollToBottom = () => {
  nextTick(() => {
    if (chatMainRef.value) {
      chatMainRef.value.scrollTop = chatMainRef.value.scrollHeight
    }
  })
}

// 渲染Markdown
const renderMarkdown = (content: string) => {
  if (!content) return ''
  return marked(content)
}

// 解析来源
const parseSources = (sources: string) => {
  try {
    const parsed = JSON.parse(sources || '[]')
    return parsed.slice(0, 3) // 最多显示3个来源
  } catch {
    return []
  }
}

// 监听消息变化自动滚动
watch(messages, () => {
  scrollToBottom()
}, { deep: true })

async function loadModelStatus() {
  try {
    // 拦截器已解包 {code,data,message}，res 直接是 status VO
    const cfg: any = await modelConfigApi.status() || {}
    isDemoMode.value = cfg.demoMode ?? (!cfg.llmKeyConfigured || cfg.llmProvider === 'mock')
  } catch { /* 状态接口不可用时按已配置处理，避免误报演示模式 */ }
}

onMounted(() => {
  loadKnowledgeBases()
  loadModelStatus()
})
</script>

<style scoped>
.chat-view {
  height: calc(100vh - 150px);
}

.session-list {
  background: #fff;
  border-right: 1px solid #eee;
  display: flex;
  flex-direction: column;
}

.session-header {
  padding: 16px;
  display: flex;
  justify-content: space-between;
  align-items: center;
  border-bottom: 1px solid #eee;
}

.kb-selector {
  padding: 12px 16px;
  border-bottom: 1px solid #eee;
}

.multi-kb-toggle {
  padding: 8px 16px;
  border-bottom: 1px solid #eee;
}

.multi-kb-selector {
  padding: 8px 16px 12px;
  border-bottom: 1px solid #eee;
}

.sessions {
  flex: 1;
  overflow-y: auto;
  padding: 8px 0;
}

.session-item {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 12px 16px;
  cursor: pointer;
  border-bottom: 1px solid #f0f0f0;
}

.session-item:hover {
  background: #f5f5f5;
}

.session-item.active {
  background: #e6f7ff;
}

.session-info {
  flex: 1;
  overflow: hidden;
}

.session-title {
  font-size: 14px;
  margin-bottom: 4px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.session-meta {
  font-size: 12px;
  color: #999;
}

.chat-main {
  background: #f5f5f5;
  display: flex;
  flex-direction: column;
}

.welcome {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  color: #909399;
}

.welcome h2 {
  margin: 16px 0 8px;
  color: #303133;
}

.welcome p {
  margin-bottom: 24px;
}

.messages {
  flex: 1;
  overflow-y: auto;
  padding: 20px;
  max-width: 900px;
  margin: 0 auto;
  width: 100%;
}

.message {
  display: flex;
  gap: 12px;
  margin-bottom: 20px;
}

.message.user {
  flex-direction: row-reverse;
}

.message-content {
  flex: 1;
  max-width: calc(100% - 60px);
}

.message.user .message-content {
  text-align: right;
}

.message-text {
  background: #fff;
  padding: 12px 16px;
  border-radius: 8px;
  display: inline-block;
  text-align: left;
  word-break: break-word;
  white-space: pre-wrap;
  line-height: 1.6;
}

.message.user .message-text {
  background: #e6f7ff;
}

.message.loading .message-content {
  display: flex;
  align-items: center;
  gap: 8px;
  color: #909399;
}

.message-sources {
  margin-top: 8px;
  padding: 8px 12px;
  background: #f5f7fa;
  border-radius: 4px;
  font-size: 12px;
}

.sources-title {
  display: flex;
  align-items: center;
  gap: 4px;
  color: #909399;
  margin-bottom: 4px;
}

.source-item {
  display: flex;
  gap: 4px;
  margin-bottom: 2px;
  color: #606266;
}

.source-index {
  color: #409eff;
}

.source-content {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  max-width: 300px;
}

.chat-input {
  background: #fff;
  border-top: 1px solid #eee;
  padding: 12px 24px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.input-container {
  display: flex;
  gap: 12px;
  align-items: flex-end;
}

.input-container .el-textarea {
  flex: 1;
}

.input-tip {
  display: flex;
  justify-content: space-between;
  font-size: 12px;
  color: #909399;
}

.input-actions {
  display: flex;
  align-items: center;
  gap: 16px;
}

/* 沉浸模式：局部深色覆盖（置于 scoped 末尾以覆盖上面的浅色规则） */
.chat-view {
  background: #0f1424;
  padding: 12px;
  border-radius: 16px;
}
.session-list,
.session-header,
.kb-selector,
.multi-kb-toggle,
.multi-kb-selector,
.sessions li,
.input-area {
  background: #171e31 !important;
  border-color: rgba(255, 255, 255, .08) !important;
  color: #e8ecf7;
}
.session-list { background: #141a2b !important; }
.session-title, .session-time, .input-tip, .sessions li, .empty-sessions {
  color: #9aa7c7 !important;
}
.message-text {
  background: rgba(255, 255, 255, .07) !important;
  color: #e8ecf7;
}
.message.user .message-text {
  background: #4f46e5 !important;
  color: #fff;
}
.message-sources { background: rgba(255, 255, 255, .05) !important; }
.sources-title, .source-name, .source-excerpt { color: #9aa7c7 !important; }
.input-area { background: #141a2b !important; }
:deep(.el-textarea__inner),
:deep(.el-input__wrapper) {
  background: rgba(255, 255, 255, .06) !important;
  box-shadow: 0 0 0 1px rgba(255, 255, 255, .12) inset !important;
  color: #e8ecf7 !important;
}
:deep(.el-input__inner) { color: #e8ecf7 !important; }
:deep(.el-checkbox__label) { color: #9aa7c7 !important; }
</style>