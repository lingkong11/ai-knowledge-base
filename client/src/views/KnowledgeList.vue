<template>
  <div class="knowledge-list">
    <!-- 顶部工具栏 -->
    <div class="toolbar">
      <!-- 分类筛选 -->
      <div class="category-filter">
        <el-tag
          :type="activeCategory === 'all' ? 'primary' : 'info'"
          class="filter-tag"
          @click="activeCategory = 'all'"
          style="cursor:pointer"
        >
          全部
        </el-tag>
        <el-tag
          v-for="cat in categories"
          :key="cat.id"
          :type="activeCategory === cat.id ? 'primary' : 'info'"
          class="filter-tag"
          @click="activeCategory = cat.id"
          style="cursor:pointer"
        >
          {{ cat.name }}
        </el-tag>
        <el-button text size="small" @click="showCategoryDialog = true">
          <el-icon><Plus /></el-icon> 分类
        </el-button>
      </div>
    </div>

    <!-- 加载状态 -->
    <div v-if="store.loading" class="loading-container">
      <el-skeleton :rows="5" animated />
    </div>

    <!-- 知识库列表 -->
    <el-row :gutter="20" v-else-if="filteredKBs.length > 0">
      <el-col :span="8" v-for="kb in filteredKBs" :key="kb.id">
        <el-card class="kb-card" @click="selectKnowledgeBase(kb)">
          <!-- 权限徽章 -->
          <div class="permission-badge" :class="kb.permissionLevel?.toLowerCase()">
            {{ permissionLabel(kb.permissionLevel) }}
          </div>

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
              <el-tag v-if="kb.categoryId" size="small" type="warning">
                {{ getCategoryName(kb.categoryId) }}
              </el-tag>
            </div>
            <div class="kb-meta">
              <span class="kb-status">
                <el-tag :type="getStatusType(kb.status)" size="small">
                  {{ getStatusText(kb.status) }}
                </el-tag>
              </span>
              <span class="kb-date">{{ formatDate(kb.updatedAt || kb.createdAt) }}</span>
            </div>
          </div>

          <!-- 操作菜单（编辑/删除/权限管理 — 仅OWNER/EDITOR） -->
          <div class="kb-actions" @click.stop>
            <el-dropdown trigger="click" @command="handleCommand($event, kb)">
              <el-button type="text" size="small">
                <el-icon><MoreFilled /></el-icon>
              </el-button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item command="edit" :disabled="!canEdit(kb)">
                    <el-icon><Edit /></el-icon> 编辑
                  </el-dropdown-item>
                  <el-dropdown-item command="permission" divided :disabled="!isOwner(kb)">
                    <el-icon><Key /></el-icon> 权限管理
                  </el-dropdown-item>
                  <el-dropdown-item command="delete" divided :disabled="!isOwner(kb)">
                    <el-icon><Delete /></el-icon>
                    <span style="color: #f56c6c">删除</span>
                  </el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </div>
        </el-card>
      </el-col>
    </el-row>

    <!-- 空状态 -->
    <el-empty v-else :description="store.knowledgeBases.length === 0 ? '暂无知识库，请点击右上角新建' : '当前分类下暂无知识库'">
      <el-button type="primary" @click="showCreateDialog = true">
        <el-icon><Plus /></el-icon>
        新建知识库
      </el-button>
    </el-empty>

    <!-- ─── 新建知识库对话框 ─────────────────────────────────── -->
    <el-dialog v-model="showCreateDialog" title="新建知识库" width="500px" :close-on-click-modal="false">
      <el-form :model="createForm" :rules="createRules" ref="createFormRef" label-width="100px">
        <el-form-item label="名称" prop="name">
          <el-input v-model="createForm.name" placeholder="请输入知识库名称" maxlength="50" show-word-limit />
        </el-form-item>
        <el-form-item label="分类">
          <el-select v-model="createForm.categoryId" placeholder="选择分类（可选）" clearable style="width:100%">
            <el-option v-for="cat in categories" :key="cat.id" :label="cat.name" :value="cat.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="描述" prop="description">
          <el-input v-model="createForm.description" type="textarea" placeholder="请输入描述（可选）" :rows="2" maxlength="200" />
        </el-form-item>
        <el-form-item label="切片大小">
          <el-slider v-model="createForm.chunkSize" :min="100" :max="2000" :step="100"
            :marks="{100:'100',500:'500',1000:'1000',2000:'2000'}" show-stops />
          <div class="form-tip">建议值：500字符</div>
        </el-form-item>
        <el-form-item label="切片重叠">
          <el-slider v-model="createForm.chunkOverlap" :min="0" :max="500" :step="50"
            :marks="{0:'0',250:'250',500:'500'}" />
          <div class="form-tip">建议值：50字符，保持语义连贯</div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="showCreateDialog = false">取消</el-button>
        <el-button type="primary" @click="handleCreate" :loading="creating">确定创建</el-button>
      </template>
    </el-dialog>

    <!-- ─── 编辑对话框 ──────────────────────────────────────── -->
    <el-dialog v-model="showEditDialog" title="编辑知识库" width="500px">
      <el-form :model="editForm" label-width="100px">
        <el-form-item label="名称">
          <el-input v-model="editForm.name" />
        </el-form-item>
        <el-form-item label="分类">
          <el-select v-model="editForm.categoryId" placeholder="选择分类" clearable style="width:100%">
            <el-option v-for="cat in categories" :key="cat.id" :label="cat.name" :value="cat.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="描述">
          <el-input v-model="editForm.description" type="textarea" :rows="3" />
        </el-form-item>
        <el-form-item label="状态" v-if="editForm.permissionLevel === 'OWNER'">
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

    <!-- ─── 分类管理对话框 ──────────────────────────────────── -->
    <el-dialog v-model="showCategoryDialog" title="分类管理" width="500px">
      <div class="category-manager">
        <!-- 新建分类 -->
        <div class="category-create">
          <el-input v-model="newCategoryName" placeholder="输入新分类名称" style="width:200px" />
          <el-button type="primary" size="small" @click="createCategory" :loading="creatingCat">
            添加
          </el-button>
        </div>

        <!-- 分类列表 -->
        <el-table :data="categories" stripe size="small" class="category-table">
          <el-table-column prop="name" label="名称" />
          <el-table-column prop="sortOrder" label="排序" width="80" />
          <el-table-column label="操作" width="120">
            <template #default="{ row }">
              <el-button size="small" type="danger" text @click="deleteCategory(row.id)">
                删除
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </el-dialog>

    <!-- ─── 权限管理对话框 ──────────────────────────────────── -->
    <el-dialog v-model="showPermissionDialog" title="权限管理" width="600px">
      <div class="permission-manager">
        <p class="perm-hint">为其他用户授予「{{ currentKb?.name }}」的访问权限</p>

        <!-- 权限列表 -->
        <el-table :data="permList" stripe size="small">
          <el-table-column label="用户ID" prop="userId">
            <template #default="{ row }">
              <code>{{ row.userId?.substring(0, 8) }}...</code>
            </template>
          </el-table-column>
          <el-table-column label="权限" width="100">
            <template #default="{ row }">
              <el-tag :type="row.permission === 'EDITOR' ? 'success' : 'info'" size="small">
                {{ row.permission === 'EDITOR' ? '编辑者' : '查看者' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="100">
            <template #default="{ row }">
              <el-button size="small" type="danger" text @click="revokePerm(row.userId)">
                撤销
              </el-button>
            </template>
          </el-table-column>
        </el-table>

        <!-- 授予权限 -->
        <div class="perm-grant" v-if="showGrantForm">
          <el-input v-model="grantUserId" placeholder="输入用户ID" style="width:200px" />
          <el-select v-model="grantPermission" style="width:120px">
            <el-option label="编辑者" value="EDITOR" />
            <el-option label="查看者" value="VIEWER" />
          </el-select>
          <el-button type="primary" size="small" @click="submitGrant">授予</el-button>
          <el-button size="small" @click="showGrantForm = false">取消</el-button>
        </div>
        <el-button v-else text type="primary" size="small" @click="showGrantForm = true">
          <el-icon><Plus /></el-icon> 授予新权限
        </el-button>
      </div>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Folder, Plus, MoreFilled, Edit, Delete, Key } from '@element-plus/icons-vue'
import { useKnowledgeBaseStore } from '@/stores'
import { categoryApi, permissionApi } from '@/api/knowledge'

const router = useRouter()
const store = useKnowledgeBaseStore()

// ─── 分类 ──────────────────────────────────────────────────────
const categories = ref<any[]>([])
const activeCategory = ref('all')
const showCategoryDialog = ref(false)
const newCategoryName = ref('')
const creatingCat = ref(false)

// ─── 知识库 ────────────────────────────────────────────────────
const showCreateDialog = ref(false)
const showEditDialog = ref(false)
const creating = ref(false)
const createFormRef = ref()
const createForm = reactive({
  name: '', description: '', categoryId: '', chunkSize: 500, chunkOverlap: 50
})
const editForm = reactive({
  id: '', name: '', description: '', categoryId: '', status: 'ACTIVE', permissionLevel: ''
})
const createRules = {
  name: [
    { required: true, message: '请输入知识库名称', trigger: 'blur' },
    { min: 2, max: 50, message: '名称长度在 2 到 50 个字符', trigger: 'blur' }
  ]
}

// ─── 权限管理 ──────────────────────────────────────────────────
const showPermissionDialog = ref(false)
const currentKb = ref<any>(null)
const permList = ref<any[]>([])
const showGrantForm = ref(false)
const grantUserId = ref('')
const grantPermission = ref('VIEWER')

// ─── 计算属性 ──────────────────────────────────────────────────
const filteredKBs = computed(() => {
  if (activeCategory.value === 'all') return store.knowledgeBases
  return store.knowledgeBases.filter(kb => kb.categoryId === activeCategory.value)
})

// ─── 分类操作 ──────────────────────────────────────────────────
async function loadCategories() {
  try {
    categories.value = await categoryApi.list()
  } catch { categories.value = [] }
}

async function createCategory() {
  if (!newCategoryName.value.trim()) { ElMessage.warning('请输入分类名称'); return }
  creatingCat.value = true
  try {
    await categoryApi.create({ name: newCategoryName.value.trim() })
    ElMessage.success('分类创建成功')
    newCategoryName.value = ''
    await loadCategories()
  } catch (e: any) { ElMessage.error(e.message) }
  finally { creatingCat.value = false }
}

async function deleteCategory(id: string) {
  try {
    await ElMessageBox.confirm('确定删除该分类？知识库不会被删除。', '确认')
    await categoryApi.delete(id)
    ElMessage.success('删除成功')
    await loadCategories()
    if (activeCategory.value === id) activeCategory.value = 'all'
  } catch (e: any) { if (e !== 'cancel') ElMessage.error(e.message) }
}

function getCategoryName(id: string) {
  return categories.value.find(c => c.id === id)?.name || ''
}

// ─── 知识库操作 ────────────────────────────────────────────────
async function handleCreate() {
  const valid = await createFormRef.value?.validate().catch(() => false)
  if (!valid) return
  creating.value = true
  try {
    await store.createKnowledgeBase({
      name: createForm.name,
      description: createForm.description,
      categoryId: createForm.categoryId || null,
      chunkSize: createForm.chunkSize,
      chunkOverlap: createForm.chunkOverlap,
      embeddingModel: 'text-embedding-ada-002',
      status: 'ACTIVE'
    })
    ElMessage.success('创建成功')
    showCreateDialog.value = false
    Object.assign(createForm, { name:'', description:'', categoryId:'', chunkSize:500, chunkOverlap:50 })
    await store.fetchKnowledgeBases()
  } catch (e: any) { ElMessage.error(e.message || '创建失败') }
  finally { creating.value = false }
}

function handleCommand(cmd: string, kb: any) {
  if (cmd === 'edit') {
    Object.assign(editForm, {
      id: kb.id, name: kb.name, description: kb.description || '',
      categoryId: kb.categoryId || '', status: kb.status, permissionLevel: kb.permissionLevel
    })
    showEditDialog.value = true
  } else if (cmd === 'permission') {
    currentKb.value = kb
    showPermissionDialog.value = true
    loadPermissions(kb.id)
  } else if (cmd === 'delete') {
    confirmDelete(kb)
  }
}

async function handleUpdate() {
  try {
    await store.updateKnowledgeBase(editForm.id, {
      name: editForm.name,
      description: editForm.description,
      categoryId: editForm.categoryId || null,
      status: editForm.status
    })
    ElMessage.success('更新成功')
    showEditDialog.value = false
    await store.fetchKnowledgeBases()
  } catch (e: any) { ElMessage.error(e.message) }
}

async function confirmDelete(kb: any) {
  try {
    await ElMessageBox.confirm(
      `确定删除知识库「${kb.name}」吗？此操作不可恢复！`,
      '危险操作', { type: 'error', confirmButtonText: '确认删除' }
    )
    await store.deleteKnowledgeBase(kb.id)
    ElMessage.success('删除成功')
  } catch (e: any) { if (e !== 'cancel') ElMessage.error(e.message || '删除失败') }
}

// ─── 权限操作 ──────────────────────────────────────────────────
function canEdit(kb: any) { return kb.permissionLevel === 'OWNER' || kb.permissionLevel === 'EDITOR' }
function isOwner(kb: any) { return kb.permissionLevel === 'OWNER' }

async function loadPermissions(kbId: string) {
  try { permList.value = await permissionApi.list(kbId) } catch { permList.value = [] }
}

async function submitGrant() {
  if (!grantUserId.value.trim()) { ElMessage.warning('请输入用户ID'); return }
  try {
    await permissionApi.grant(currentKb.value.id, grantUserId.value.trim(), grantPermission.value)
    ElMessage.success('授权成功')
    grantUserId.value = ''
    showGrantForm.value = false
    await loadPermissions(currentKb.value.id)
  } catch (e: any) { ElMessage.error(e.message) }
}

async function revokePerm(userId: string) {
  try {
    await ElMessageBox.confirm('确定撤销该用户的权限？', '确认')
    await permissionApi.revoke(currentKb.value.id, userId)
    ElMessage.success('撤销成功')
    await loadPermissions(currentKb.value.id)
  } catch (e: any) { if (e !== 'cancel') ElMessage.error(e.message) }
}

// ─── 工具 ──────────────────────────────────────────────────────
function selectKnowledgeBase(kb: any) {
  store.setCurrentKnowledgeBase(kb)
  router.push({ path: '/documents', query: { kbId: kb.id } })
}
function permissionLabel(level: string) {
  return { OWNER: '属主', EDITOR: '编辑', VIEWER: '查看' }[level] || level
}
function getStatusType(s: string) {
  return { ACTIVE: 'success', INACTIVE: 'info', PROCESSING: 'warning' }[s] || 'info'
}
function getStatusText(s: string) {
  return { ACTIVE: '已激活', INACTIVE: '已停用', PROCESSING: '处理中' }[s] || s
}
function formatDate(iso: string) {
  return iso ? new Date(iso).toLocaleDateString('zh-CN') : ''
}

onMounted(async () => {
  await store.fetchKnowledgeBases()
  await loadCategories()
})
</script>

<style scoped>
.knowledge-list { min-height: calc(100vh - 150px); }
.loading-container { padding: 20px; }
.kb-card { margin-bottom: 20px; cursor: pointer; position: relative; transition: all 0.3s; }
.kb-card:hover { transform: translateY(-4px); box-shadow: 0 4px 12px rgba(0,0,0,0.15); }

.permission-badge {
  position: absolute; top: 12px; right: 12px;
  font-size: 11px; padding: 2px 8px; border-radius: 10px;
  font-weight: 500;
}
.permission-badge.owner { background: #fef0f0; color: #f56c6c; }
.permission-badge.editor { background: #f0f9eb; color: #67c23a; }
.permission-badge.viewer { background: #ecf5ff; color: #409eff; }

.kb-icon { text-align: center; color: #409eff; margin-bottom: 16px; }
.kb-info {}
.kb-name { font-size: 16px; font-weight: 600; color: #303133; margin-bottom: 8px; }
.kb-description { font-size: 13px; color: #909399; margin-bottom: 8px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.kb-stats { display: flex; gap: 6px; flex-wrap: wrap; margin-bottom: 8px; }
.kb-meta { display: flex; justify-content: space-between; align-items: center; }
.kb-date { font-size: 12px; color: #c0c4cc; }
.kb-actions { position: absolute; bottom: 12px; right: 12px; }

.toolbar { margin-bottom: 16px; }
.category-filter { display: flex; gap: 8px; align-items: center; flex-wrap: wrap; }
.filter-tag { cursor: pointer; }

.form-tip { font-size: 12px; color: #909399; margin-top: 4px; }

.category-manager {}
.category-create { display: flex; gap: 8px; margin-bottom: 16px; }
.category-table { margin-top: 12px; }

.permission-manager {}
.perm-hint { font-size: 14px; color: #606266; margin-bottom: 12px; }
.perm-grant { display: flex; gap: 8px; align-items: center; margin-top: 12px; }
</style>
