<template>
  <div class="settings-view">
    <!-- 用户信息卡片 -->
    <el-card class="user-card" shadow="hover">
      <template #header>
        <span>当前用户</span>
      </template>
      <div class="user-info" v-if="userStore.user">
        <div class="user-row">
          <span class="label">用户名：</span>
          <span class="value">{{ userStore.user.username }}</span>
        </div>
        <div class="user-row">
          <span class="label">邮箱：</span>
          <span class="value">{{ userStore.user.email }}</span>
        </div>
        <div class="user-row">
          <span class="label">角色：</span>
          <el-tag :type="userStore.isAdmin ? 'danger' : 'info'" size="small">
            {{ userStore.isAdmin ? '管理员' : '普通用户' }}
          </el-tag>
        </div>
        <div class="user-row">
          <span class="label">Token状态：</span>
          <el-tag type="success" size="small">已登录</el-tag>
        </div>
      </div>
      <div v-else>
        <el-empty description="未登录" />
      </div>
    </el-card>

    <!-- API 配置 -->
    <el-card class="config-card" shadow="hover">
      <template #header>
        <span>AI 接口配置</span>
        <el-tag type="info" size="small">保存到浏览器本地</el-tag>
      </template>
      <el-form :model="settings" label-width="150px">
        <el-divider content-position="left">Embedding 配置</el-divider>
        <el-form-item label="API 地址">
          <el-input v-model="settings.embeddingApiUrl" placeholder="https://api.openai.com/v1/embeddings" />
        </el-form-item>
        <el-form-item label="API 密钥">
          <el-input v-model="settings.embeddingApiKey" type="password" show-password placeholder="sk-..." />
        </el-form-item>
        <el-form-item label="模型">
          <el-input v-model="settings.embeddingModel" placeholder="text-embedding-ada-002" />
        </el-form-item>

        <el-divider content-position="left">LLM 配置</el-divider>
        <el-form-item label="API 地址">
          <el-input v-model="settings.llmApiUrl" placeholder="https://api.deepseek.com/v1/chat/completions" />
        </el-form-item>
        <el-form-item label="API 密钥">
          <el-input v-model="settings.llmApiKey" type="password" show-password placeholder="sk-..." />
        </el-form-item>
        <el-form-item label="模型">
          <el-input v-model="settings.llmModel" placeholder="deepseek-chat" />
        </el-form-item>

        <el-divider content-position="left">RAG 配置</el-divider>
        <el-form-item label="检索 Top-K">
          <el-input-number v-model="settings.ragTopK" :min="1" :max="20" />
        </el-form-item>
        <el-form-item label="Provider">
          <el-select v-model="settings.llmProvider" style="width:200px">
            <el-option label="DeepSeek" value="deepseek" />
            <el-option label="OpenAI" value="openai" />
            <el-option label="Mock（离线测试）" value="mock" />
          </el-select>
        </el-form-item>

        <el-form-item>
          <el-button type="primary" @click="saveSettings">保存配置</el-button>
          <el-button @click="resetSettings">重置</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <!-- 系统信息 -->
    <el-card class="info-card" shadow="hover">
      <template #header>
        <span>系统信息</span>
      </template>
      <div class="sys-info">
        <div class="sys-row">
          <span class="label">系统版本：</span>
          <span class="value">v2.0.0</span>
        </div>
        <div class="sys-row">
          <span class="label">后端地址：</span>
          <span class="value">{{ apiBaseUrl }}</span>
        </div>
        <div class="sys-row">
          <span class="label">向量存储：</span>
          <span class="value">内存向量（无需外部依赖）</span>
        </div>
        <div class="sys-row">
          <span class="label">数据库：</span>
          <span class="value">PostgreSQL 15+</span>
        </div>
        <div class="sys-row">
          <span class="label">文档解析：</span>
          <span class="value">Apache Tika 2.9（PDF/Word/Excel/Markdown/TXT）</span>
        </div>
      </div>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { useUserStore } from '@/stores/user'

const userStore = useUserStore()
const apiBaseUrl = import.meta.env.VITE_API_BASE_URL || '/api'

const DEFAULT_SETTINGS = {
  embeddingApiUrl: 'https://api.openai.com/v1/embeddings',
  embeddingApiKey: '',
  embeddingModel: 'text-embedding-ada-002',
  llmApiUrl: 'https://api.deepseek.com/v1/chat/completions',
  llmApiKey: '',
  llmModel: 'deepseek-chat',
  llmProvider: 'deepseek',
  ragTopK: 5
}

const settings = reactive({ ...DEFAULT_SETTINGS })

function loadSettings() {
  try {
    const saved = localStorage.getItem('kb-settings')
    if (saved) {
      Object.assign(settings, JSON.parse(saved))
    }
  } catch { /* ignore */ }
}

function saveSettings() {
  localStorage.setItem('kb-settings', JSON.stringify({ ...settings }))
  ElMessage.success('配置已保存（仅保存在本浏览器）')
}

function resetSettings() {
  Object.assign(settings, DEFAULT_SETTINGS)
  localStorage.removeItem('kb-settings')
  ElMessage.info('配置已重置为默认值')
}

onMounted(() => {
  loadSettings()
})
</script>

<style scoped>
.settings-view {
  max-width: 800px;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.user-card .user-info,
.info-card .sys-info {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.user-row,
.sys-row {
  display: flex;
  gap: 8px;
  align-items: center;
  font-size: 14px;
}

.label {
  color: #909399;
  min-width: 80px;
}

.value {
  color: #303133;
}
</style>
