<template>
  <div class="knowledge-list">
    <!-- 加载状态 -->
    <div v-if="store.loading" class="loading-container">
      <el-skeleton :rows="5" animated />
    </div>
    
    <!-- 知识库列表 -->
    <el-row :gutter="20" v-else-if="store.knowledgeBases.length > 0">
      <el-col :span="8" v-for="kb in store.knowledgeBases" :key="kb.id">
        <el-card class="kb-card" @click="selectKnowledgeBase(kb)">
          <div class="kb-icon">
            <el-icon :size="48"><Folder /></el-icon>
          </div>
          <div class="kb-info">
            <div class="kb-name">{{ kb.name }}</div>
            <div class="kb-description" v-if="kb.description">
              {{ kb.description }}
            </div>
            <div class="kb-stats">
              <el-tag size="small" type="info">{{ kb.documentCount || 0 }} 文档</el-tag>
              <el-tag size="small" type="info">{{ kb.chunkCount || 0 }} 切片</el-tag>
            </div>
            <div class="kb-status">
              <el-tag :type="getStatusType(kb.status)" size="small">
                {{ getStatusText(kb.status) }}
              </el-tag>
            </div>
          </div>
          
          <!-- 操作菜单 -->
          <div class="kb-actions" @click.stop>
            <el-dropdown trigger="click" @command="handleCommand($event, kb)">
              <el-button type="text" size="small">
                <el-icon><MoreFilled /></el-icon>
              </el-button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item command="edit">编辑</el-dropdown-item>
                  <el-dropdown-item command="delete" divided>删除</el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </div>
        </el-card>
      </el-col>
    </el-row>
    
    <!-- 空状态 -->
    <el-empty v-else description="暂无知识库，请点击右上角新建">
      <el-button type="primary" @click="showCreateDialog = true">
        <el-icon><Plus /></el-icon>
        新建知识库
      </el-button>
    </el-empty>
    
    <!-- 新建知识库对话框 -->
    <el-dialog 
      v-model="showCreateDialog" 
      title="新建知识库" 
      width="500px"
      :close-on-click-modal="false"
    >
      <el-form :model="createForm" :rules="createRules" ref="createFormRef" label-width="100px">
        <el-form-item label="名称" prop="name">
          <el-input 
            v-model="createForm.name" 
            placeholder="请输入知识库名称"
            maxlength="50"
            show-word-limit
          />
        </el-form-item>
        <el-form-item label="描述" prop="description">
          <el-input 
            v-model="createForm.description" 
            type="textarea"
            placeholder="请输入知识库描述（可选）"
            :rows="3"
            maxlength="200"
          />
        </el-form-item>
        <el-form-item label="切片大小">
          <el-slider 
            v-model="createForm.chunkSize" 
            :min="100" 
            :max="2000" 
            :step="100"
            :marks="{100: '100', 500: '500', 1000: '1000', 2000: '2000'}"
            show-stops
          />
          <div class="form-tip">建议值：500字符，较大的值可保留更多上下文</div>
        </el-form-item>
        <el-form-item label="切片重叠">
          <el-slider 
            v-model="createForm.chunkOverlap" 
            :min="0" 
            :max="500" 
            :step="50"
            :marks="{0: '0', 250: '250', 500: '500'}"
          />
          <div class="form-tip">建议值：50字符，用于保持切片间的语义连贯</div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="showCreateDialog = false">取消</el-button>
        <el-button type="primary" @click="handleCreate" :loading="creating">
          确定创建
        </el-button>
      </template>
    </el-dialog>
    
    <!-- 编辑对话框 -->
    <el-dialog 
      v-model="showEditDialog" 
      title="编辑知识库" 
      width="500px"
    >
      <el-form :model="editForm" ref="editFormRef" label-width="100px">
        <el-form-item label="名称">
          <el-input v-model="editForm.name" />
        </el-form-item>
        <el-form-item label="描述">
          <el-input v-model="editForm.description" type="textarea" :rows="3" />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="editForm.status">
            <el-option label="激活" value="ACTIVE" />
            <el-option label="停用" value="INACTIVE" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="showEditDialog = false">取消</el-button>
        <el-button type="primary" @click="handleUpdate">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted, computed } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useKnowledgeBaseStore } from '@/stores'

const router = useRouter()
const store = useKnowledgeBaseStore()

const showCreateDialog = ref(false)
const showEditDialog = ref(false)
const creating = ref(false)
const createFormRef = ref()
const editFormRef = ref()

const createForm = reactive({
  name: '',
  description: '',
  chunkSize: 500,
  chunkOverlap: 50
})

const editForm = reactive({
  id: '',
  name: '',
  description: '',
  status: 'ACTIVE'
})

const createRules = {
  name: [
    { required: true, message: '请输入知识库名称', trigger: 'blur' },
    { min: 2, max: 50, message: '名称长度在 2 到 50 个字符', trigger: 'blur' }
  ]
}

const loadKnowledgeBases = async () => {
  await store.fetchKnowledgeBases()
}

const handleCreate = async () => {
  if (!createFormRef.value) return
  
  await createFormRef.value.validate(async (valid) => {
    if (!valid) return
    
    creating.value = true
    try {
      await store.createKnowledgeBase({
        name: createForm.name,
        description: createForm.description,
        chunkSize: createForm.chunkSize,
        chunkOverlap: createForm.chunkOverlap,
        embeddingModel: 'text-embedding-ada-002',
        status: 'ACTIVE'
      })
      
      ElMessage.success('创建成功')
      showCreateDialog.value = false
      
      // 重置表单
      createForm.name = ''
      createForm.description = ''
      createForm.chunkSize = 500
      createForm.chunkOverlap = 50
      
    } catch (error: any) {
      ElMessage.error(error.message || '创建失败')
    } finally {
      creating.value = false
    }
  })
}

const handleCommand = async (command: string, kb: any) => {
  if (command === 'edit') {
    editForm.id = kb.id
    editForm.name = kb.name
    editForm.description = kb.description || ''
    editForm.status = kb.status
    showEditDialog.value = true
  } else if (command === 'delete') {
    try {
      await ElMessageBox.confirm(
        `确定要删除知识库「${kb.name}」吗？此操作将同时删除所有关联的文档和向量数据。`,
        '删除确认',
        { type: 'warning', confirmButtonText: '确定删除', cancelButtonText: '取消' }
      )
      
      await store.deleteKnowledgeBase(kb.id)
      ElMessage.success('删除成功')
    } catch (error: any) {
      if (error !== 'cancel') {
        ElMessage.error(error.message || '删除失败')
      }
    }
  }
}

const handleUpdate = async () => {
  try {
    await store.updateKnowledgeBase(editForm.id, {
      name: editForm.name,
      description: editForm.description,
      status: editForm.status
    })
    
    ElMessage.success('更新成功')
    showEditDialog.value = false
  } catch (error: any) {
    ElMessage.error(error.message || '更新失败')
  }
}

const selectKnowledgeBase = (kb: any) => {
  store.setCurrentKnowledgeBase(kb)
  router.push({ path: '/documents', query: { kbId: kb.id } })
}

const getStatusType = (status: string) => {
  const types: Record<string, string> = {
    'ACTIVE': 'success',
    'INACTIVE': 'info',
    'PROCESSING': 'warning'
  }
  return types[status] || 'info'
}

const getStatusText = (status: string) => {
  const texts: Record<string, string> = {
    'ACTIVE': '已激活',
    'INACTIVE': '已停用',
    'PROCESSING': '处理中'
  }
  return texts[status] || status
}

onMounted(() => {
  loadKnowledgeBases()
})
</script>

<style scoped>
.knowledge-list {
  min-height: calc(100vh - 150px);
}

.loading-container {
  padding: 20px;
}

.kb-card {
  margin-bottom: 20px;
  cursor: pointer;
  position: relative;
  transition: all 0.3s;
}

.kb-card:hover {
  transform: translateY(-4px);
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.15);
}

.kb-icon {
  text-align: center;
  color: #409eff;
  margin-bottom: 16px;
}

.kb-info {
  text-align: center;
}

.kb-name {
  font-size: 16px;
  font-weight: 500;
  margin-bottom: 8px;
  color: #303133;
}

.kb-description {
  font-size: 12px;
  color: #909399;
  margin-bottom: 12px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.kb-stats {
  display: flex;
  justify-content: center;
  gap: 8px;
  margin-bottom: 12px;
}

.kb-actions {
  position: absolute;
  top: 12px;
  right: 12px;
}

.form-tip {
  font-size: 12px;
  color: #909399;
  margin-top: 4px;
}
</style>