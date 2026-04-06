<template>
  <div class="settings-view">
    <el-card>
      <template #header>
        <span>系统配置</span>
      </template>
      
      <el-form :model="settings" label-width="150px">
        <el-divider content-position="left">Embedding配置</el-divider>
        
        <el-form-item label="API地址">
          <el-input v-model="settings.embeddingApiUrl" />
        </el-form-item>
        <el-form-item label="API密钥">
          <el-input v-model="settings.embeddingApiKey" type="password" show-password />
        </el-form-item>
        <el-form-item label="模型">
          <el-input v-model="settings.embeddingModel" />
        </el-form-item>
        
        <el-divider content-position="left">LLM配置</el-divider>
        
        <el-form-item label="API地址">
          <el-input v-model="settings.llmApiUrl" />
        </el-form-item>
        <el-form-item label="API密钥">
          <el-input v-model="settings.llmApiKey" type="password" show-password />
        </el-form-item>
        <el-form-item label="模型">
          <el-input v-model="settings.llmModel" />
        </el-form-item>
        
        <el-divider content-position="left">RAG配置</el-divider>
        
        <el-form-item label="检索Top-K">
          <el-input-number v-model="settings.ragTopK" :min="1" :max="20" />
        </el-form-item>
        
        <el-form-item>
          <el-button type="primary" @click="saveSettings">保存配置</el-button>
        </el-form-item>
      </el-form>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage } from 'element-plus'

const settings = ref({
  embeddingApiUrl: 'https://api.openai.com/v1/embeddings',
  embeddingApiKey: '',
  embeddingModel: 'text-embedding-ada-002',
  llmApiUrl: 'https://api.deepseek.com/v1/chat/completions',
  llmApiKey: '',
  llmModel: 'deepseek-chat',
  ragTopK: 5
})

const saveSettings = () => {
  // 保存到localStorage
  localStorage.setItem('kb-settings', JSON.stringify(settings.value))
  ElMessage.success('配置已保存')
}
</script>

<style scoped>
.settings-view {
  max-width: 800px;
  margin: 0 auto;
}
</style>
