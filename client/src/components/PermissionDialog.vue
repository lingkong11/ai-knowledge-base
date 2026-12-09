<template>
  <el-dialog
    v-model="visible"
    title="知识库权限管理"
    width="600px"
    :close-on-click-modal="false"
    @close="handleClose"
  >
    <!-- 当前知识库信息 -->
    <div class="kb-info" v-if="knowledgeBase">
      <el-icon :size="24"><Folder /></el-icon>
      <span class="kb-name">{{ knowledgeBase.name }}</span>
      <el-tag size="small" type="info">{{ knowledgeBase.documentCount || 0 }} 文档</el-tag>
    </div>

    <!-- 权限列表 -->
    <el-table :data="permissions" v-loading="loading" style="margin-top: 16px">
      <el-table-column prop="userName" label="用户" width="120">
        <template #default="{ row }">
          <div class="user-cell">
            <el-avatar :size="28" :icon="UserFilled" />
            <span>{{ row.userName || row.userId }}</span>
          </div>
        </template>
      </el-table-column>
      <el-table-column prop="permission" label="权限级别" width="120">
        <template #default="{ row }">
          <el-tag :type="permissionType(row.permission)">
            {{ permissionLabel(row.permission) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="grantedAt" label="授权时间" width="160">
        <template #default="{ row }">
          {{ formatDate(row.grantedAt) }}
        </template>
      </el-table-column>
      <el-table-column label="操作" width="100" fixed="right">
        <template #default="{ row }">
          <el-button
            v-if="row.permission !== 'OWNER'"
            type="danger"
            link
            size="small"
            @click="handleRevoke(row)"
          >
            移除
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <!-- 空状态 -->
    <el-empty v-if="!loading && permissions.length === 0" description="暂无权限记录" />

    <!-- 添加权限 -->
    <div class="add-permission" v-if="canManage">
      <el-divider>添加成员</el-divider>
      <el-form :model="form" inline>
        <el-form-item label="用户">
          <el-select
            v-model="form.userId"
            filterable
            remote
            placeholder="搜索用户"
            :remote-method="searchUsers"
            :loading="userSearchLoading"
            style="width: 200px"
          >
            <el-option
              v-for="user in userOptions"
              :key="user.id"
              :label="user.username"
              :value="user.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="权限">
          <el-select v-model="form.permission" style="width: 120px">
            <el-option label="编辑者" value="EDITOR" />
            <el-option label="查看者" value="VIEWER" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="handleGrant" :loading="granting">
            授权
          </el-button>
        </el-form-item>
      </el-form>
    </div>

    <template #footer>
      <el-button @click="visible = false">关闭</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { ref, computed, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Folder, UserFilled } from '@element-plus/icons-vue'
import { permissionApi } from '@/api/knowledge'
import * as adminApi from '@/api/admin'

const props = defineProps<{
  modelValue: boolean
  knowledgeBase: any
  currentUserId: string
}>()

const emit = defineEmits<{ 'update:modelValue': [val: boolean] }>()

const visible = computed({
  get: () => props.modelValue,
  set: (val) => emit('update:modelValue', val)
})

// 是否可管理（OWNER 或 ADMIN）
const canManage = computed(() => {
  if (!props.knowledgeBase) return false
  const currentPerm = permissions.value.find(p => p.userId === props.currentUserId)
  return currentPerm?.permission === 'OWNER' || currentPerm?.permission === 'ADMIN'
})

const loading = ref(false)
const permissions = ref<any[]>([])

// 加载权限列表
const loadPermissions = async () => {
  if (!props.knowledgeBase?.id) return
  loading.value = true
  try {
    permissions.value = await permissionApi.list(props.knowledgeBase.id)
  } catch (error: any) {
    ElMessage.error('加载权限列表失败: ' + error.message)
  } finally {
    loading.value = false
  }
}

// 监听对话框打开
watch(() => props.modelValue, (val) => {
  if (val && props.knowledgeBase) {
    loadPermissions()
  }
})

// 用户搜索
const userSearchLoading = ref(false)
const userOptions = ref<any[]>([])

const searchUsers = async (query: string) => {
  if (query.length < 2) return
  userSearchLoading.value = true
  try {
    const result = await adminApi.getUsers({ query, page: 0, size: 10 })
    // 过滤已有权限的用户
    const existingIds = permissions.value.map(p => p.userId)
    userOptions.value = result.content.filter((u: any) => !existingIds.includes(u.id))
  } catch (error) {
    console.error('搜索用户失败', error)
  } finally {
    userSearchLoading.value = false
  }
}

// 授权表单
const form = ref({
  userId: '',
  permission: 'VIEWER'
})
const granting = ref(false)

const handleGrant = async () => {
  if (!form.value.userId) {
    ElMessage.warning('请选择用户')
    return
  }
  granting.value = true
  try {
    await permissionApi.grant(props.knowledgeBase.id, form.value.userId, form.value.permission)
    ElMessage.success('授权成功')
    form.value = { userId: '', permission: 'VIEWER' }
    await loadPermissions()
  } catch (error: any) {
    ElMessage.error('授权失败: ' + error.message)
  } finally {
    granting.value = false
  }
}

// 撤销权限
const handleRevoke = async (row: any) => {
  try {
    await ElMessageBox.confirm(
      `确定要移除 ${row.userName || row.userId} 的权限吗？`,
      '确认移除',
      { type: 'warning' }
    )
    await permissionApi.revoke(props.knowledgeBase.id, row.userId)
    ElMessage.success('移除成功')
    await loadPermissions()
  } catch (error: any) {
    if (error !== 'cancel') {
      ElMessage.error('移除失败: ' + error.message)
    }
  }
}

// 权限标签
const permissionLabel = (perm: string) => {
  const map: Record<string, string> = {
    OWNER: '所有者',
    ADMIN: '管理员',
    EDITOR: '编辑者',
    VIEWER: '查看者'
  }
  return map[perm] || perm
}

const permissionType = (perm: string) => {
  const map: Record<string, any> = {
    OWNER: 'danger',
    ADMIN: 'warning',
    EDITOR: 'success',
    VIEWER: 'info'
  }
  return map[perm] || 'info'
}

// 日期格式化
const formatDate = (date: string) => {
  if (!date) return '-'
  return new Date(date).toLocaleString('zh-CN')
}

const handleClose = () => {
  permissions.value = []
  form.value = { userId: '', permission: 'VIEWER' }
}
</script>

<style scoped>
.kb-info {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px;
  background: var(--el-fill-color-light);
  border-radius: 8px;
}

.kb-name {
  font-weight: 500;
  flex: 1;
}

.user-cell {
  display: flex;
  align-items: center;
  gap: 8px;
}

.add-permission {
  margin-top: 16px;
}
</style>
