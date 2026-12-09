<template>
  <div class="settings-view">
    <!-- 用户信息卡片 -->
    <el-card class="user-card" shadow="hover">
      <template #header>
        <span>个人信息</span>
        <el-button v-if="!isEditing" type="primary" size="small" @click="startEdit">编辑</el-button>
        <el-button v-else type="success" size="small" @click="saveProfile" :loading="saving">保存</el-button>
        <el-button v-if="isEditing" size="small" @click="cancelEdit">取消</el-button>
      </template>
      <div class="user-info" v-if="userStore.user || profile">
        <div class="user-row">
          <span class="label">用户名：</span>
          <el-input v-if="isEditing" v-model="profileForm.username" style="width: 200px" />
          <span v-else class="value">{{ profile?.username || userStore.user?.username }}</span>
        </div>
        <div class="user-row">
          <span class="label">邮箱：</span>
          <el-input v-if="isEditing" v-model="profileForm.email" style="width: 200px" />
          <span v-else class="value">{{ profile?.email || userStore.user?.email }}</span>
        </div>
        <div class="user-row">
          <span class="label">角色：</span>
          <el-tag :type="userStore.isAdmin ? 'danger' : 'info'" size="small">
            {{ userStore.isAdmin ? '管理员' : '普通用户' }}
          </el-tag>
        </div>
        <div class="user-row">
          <span class="label">注册时间：</span>
          <span class="value">{{ formatDate(profile?.createdAt) }}</span>
        </div>
      </div>
      <div v-else>
        <el-skeleton :rows="3" animated />
      </div>
    </el-card>

    <!-- 修改密码卡片 -->
    <el-card class="password-card" shadow="hover">
      <template #header>
        <span>修改密码</span>
      </template>
      <el-form :model="passwordForm" label-width="120px" style="max-width: 400px">
        <el-form-item label="旧密码">
          <el-input v-model="passwordForm.oldPassword" type="password" show-password placeholder="请输入旧密码" />
        </el-form-item>
        <el-form-item label="新密码">
          <el-input v-model="passwordForm.newPassword" type="password" show-password placeholder="请输入新密码（至少6位）" />
        </el-form-item>
        <el-form-item label="确认新密码">
          <el-input v-model="passwordForm.confirmPassword" type="password" show-password placeholder="请再次输入新密码" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="changePassword" :loading="changingPassword">修改密码</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <!-- API 配置：仅管理员可见（后端接口为 ADMIN-only，普通用户调用必 403） -->
    <el-card class="config-card" shadow="hover" v-if="userStore.isAdmin">
      <template #header>
        <span>AI 接口配置</span>
        <el-tag type="success" size="small">服务端配置 · 即时生效</el-tag>
      </template>
      <el-form :model="settings" label-width="150px">
        <el-divider content-position="left">Embedding 配置</el-divider>
        <el-form-item label="API 地址">
          <el-input v-model="settings.embeddingApiUrl" placeholder="https://api.openai.com/v1/embeddings" />
        </el-form-item>
        <el-form-item label="API 密钥">
          <el-input v-model="settings.embeddingApiKey" type="password" show-password placeholder="留空表示不修改密钥" />
        </el-form-item>
        <el-form-item label="模型">
          <el-input v-model="settings.embeddingModel" placeholder="text-embedding-ada-002" />
        </el-form-item>

        <el-divider content-position="left">LLM 配置</el-divider>
        <el-form-item label="API 地址">
          <el-input v-model="settings.llmApiUrl" placeholder="https://api.deepseek.com/v1/chat/completions" />
        </el-form-item>
        <el-form-item label="API 密钥">
          <el-input v-model="settings.llmApiKey" type="password" show-password placeholder="留空表示不修改密钥" />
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
          <el-button @click="testConnection">测试连接</el-button>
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
        <div class="sys-row" v-if="!userStore.isAdmin">
          <span class="label">当前模型：</span>
          <span class="value">{{ settings.llmProvider }}</span>
        </div>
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
          <span class="value">PostgreSQL + pgvector（HNSW 索引）</span>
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
import { profileApi, modelConfigApi } from '@/api'

const userStore = useUserStore()
const apiBaseUrl = import.meta.env.VITE_API_BASE_URL || '/api'

// 个人信息相关
const profile = ref<any>(null)
const isEditing = ref(false)
const saving = ref(false)
const profileForm = reactive({
  username: '',
  email: ''
})

// 密码修改相关
const changingPassword = ref(false)
const passwordForm = reactive({
  oldPassword: '',
  newPassword: '',
  confirmPassword: ''
})

const DEFAULT_SETTINGS = {
  embeddingApiUrl: 'https://api.openai.com/v1/embeddings',
  embeddingApiKey: '',
  embeddingModel: 'text-embedding-ada-002',
  llmApiUrl: 'https://api.deepseek.com/v1/chat/completions',
  llmApiKey: '',
  llmModel: 'deepseek-chat',
  llmProvider: 'deepseek',
  embeddingProvider: 'openai',
  ragTopK: 5,
  llmApiKeyMasked: '',
  embeddingApiKeyMasked: ''
}

const settings = reactive({ ...DEFAULT_SETTINGS })

// 加载个人信息
async function loadProfile() {
  try {
    // 拦截器已解包 {code,data,message}，res 直接是 profile 对象
    const res: any = await profileApi.getProfile()
    profile.value = res || {}
    profileForm.username = profile.value.username || ''
    profileForm.email = profile.value.email || ''
  } catch (error: any) {
    console.error('加载个人信息失败:', error)
  }
}

// 开始编辑
function startEdit() {
  profileForm.username = profile.value?.username || userStore.user?.username || ''
  profileForm.email = profile.value?.email || userStore.user?.email || ''
  isEditing.value = true
}

// 取消编辑
function cancelEdit() {
  isEditing.value = false
}

// 保存个人信息
async function saveProfile() {
  if (!profileForm.username.trim()) {
    ElMessage.warning('用户名不能为空')
    return
  }

  saving.value = true
  try {
    await profileApi.updateProfile({
      username: profileForm.username,
      email: profileForm.email
    })
    ElMessage.success('个人信息已更新')
    await loadProfile()
    isEditing.value = false

    // 更新 store 中的用户信息
    if (userStore.user) {
      userStore.user.username = profileForm.username
    }
  } catch (error: any) {
    ElMessage.error(error.message || '更新失败')
  } finally {
    saving.value = false
  }
}

// 修改密码
async function changePassword() {
  if (!passwordForm.oldPassword) {
    ElMessage.warning('请输入旧密码')
    return
  }
  if (!passwordForm.newPassword || passwordForm.newPassword.length < 6) {
    ElMessage.warning('新密码长度不能少于6位')
    return
  }
  if (passwordForm.newPassword !== passwordForm.confirmPassword) {
    ElMessage.warning('两次输入的新密码不一致')
    return
  }

  changingPassword.value = true
  try {
    await profileApi.changePassword({
      oldPassword: passwordForm.oldPassword,
      newPassword: passwordForm.newPassword
    })
    ElMessage.success('密码修改成功')
    passwordForm.oldPassword = ''
    passwordForm.newPassword = ''
    passwordForm.confirmPassword = ''
  } catch (error: any) {
    ElMessage.error(error.message || '密码修改失败')
  } finally {
    changingPassword.value = false
  }
}

// 格式化日期
function formatDate(dateStr: string): string {
  if (!dateStr) return '-'
  const date = new Date(dateStr)
  return date.toLocaleDateString('zh-CN', { year: 'numeric', month: '2-digit', day: '2-digit' })
}

async function loadSettings() {
  try {
    // 拦截器已解包 {code,data,message}，res 直接是配置 VO
    const cfg: any = await modelConfigApi.get() || {}
    settings.embeddingApiUrl = cfg.embeddingApiUrl || settings.embeddingApiUrl
    settings.embeddingModel = cfg.embeddingModel || settings.embeddingModel
    settings.llmApiUrl = cfg.llmApiUrl || settings.llmApiUrl
    settings.llmModel = cfg.llmModel || settings.llmModel
    settings.llmProvider = cfg.llmProvider || settings.llmProvider
    settings.ragTopK = cfg.ragTopK || settings.ragTopK
    settings.embeddingApiKey = ''
    settings.llmApiKey = ''
    if (cfg.llmKeyConfigured) settings.llmApiKeyMasked = cfg.llmApiKeyMasked
    if (cfg.embeddingKeyConfigured) settings.embeddingApiKeyMasked = cfg.embeddingApiKeyMasked
  } catch (e: any) {
    ElMessage.warning(e.message || '无法加载服务端配置，显示默认值')
  }
}

async function saveSettings() {
  try {
    const payload: Record<string, unknown> = {
      llmProvider: settings.llmProvider,
      llmApiUrl: settings.llmApiUrl,
      llmModel: settings.llmModel,
      embeddingProvider: settings.embeddingProvider,
      embeddingApiUrl: settings.embeddingApiUrl,
      embeddingModel: settings.embeddingModel,
      ragTopK: settings.ragTopK
    }
    if (settings.llmApiKey) payload.llmApiKey = settings.llmApiKey
    if (settings.embeddingApiKey) payload.embeddingApiKey = settings.embeddingApiKey
    await modelConfigApi.update(payload)
    settings.llmApiKey = ''
    settings.embeddingApiKey = ''
    ElMessage.success('配置已保存到服务端，即时生效（无需重启）')
    await loadSettings()
  } catch (e: any) {
    ElMessage.error(e.message || '保存失败')
  }
}

async function testConnection() {
  try {
    // 拦截器已解包 {code,data,message}，res 直接是 {provider, configured}
    const res: any = await modelConfigApi.test('llm')
    ElMessage[res?.configured ? 'success' : 'warning'](
      res?.configured ? '密钥已配置（连接测试需在服务端验证）' : '尚未配置密钥，当前为演示模式')
  } catch (e: any) {
    ElMessage.error(e.message || '测试失败')
  }
}

function resetSettings() {
  Object.assign(settings, DEFAULT_SETTINGS)
  ElMessage.info('已重置为默认值，点击保存后生效')
}

onMounted(() => {
  // AI 配置接口仅 ADMIN 可访问：普通用户跳过，避免无谓 403
  if (userStore.isAdmin) {
    loadSettings()
  } else {
    loadModelStatus()
  }
  loadProfile()
})

/** 普通用户只读的模型状态（来自任意登录用户可访问的 status 端点）。 */
async function loadModelStatus() {
  try {
    const status: any = await modelConfigApi.status()
    settings.llmProvider = status?.llmProvider || settings.llmProvider
  } catch { /* 状态不可用时保留默认值 */ }
}
</script>

<style scoped>
.settings-view {
  max-width: 800px;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.user-card .user-info,
.password-card .form-info,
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
