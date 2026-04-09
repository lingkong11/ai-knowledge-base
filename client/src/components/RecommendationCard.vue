<template>
  <div class="recommendation-card">
    <div class="card-header">
      <el-icon><Star /></el-icon>
      <span>{{ title }}</span>
    </div>

    <div v-if="loading" class="loading">
      <el-icon class="is-loading"><Loading /></el-icon>
      加载中...
    </div>

    <div v-else-if="recommendations.length === 0" class="empty">
      暂无推荐
    </div>

    <div v-else class="recommendations">
      <div
        v-for="(item, index) in recommendations"
        :key="item.id"
        class="recommendation-item"
        @click="handleClick(item)"
      >
        <div class="item-rank" :class="getRankClass(index)">
          {{ index + 1 }}
        </div>
        <div class="item-info">
          <div class="item-name">{{ item.fileName }}</div>
          <div class="item-reason">{{ item.reason }}</div>
        </div>
        <el-tag :type="getFileTypeTag(item.fileType)" size="small">
          {{ item.fileType }}
        </el-tag>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { Star, Loading } from '@element-plus/icons-vue'
import { recommendationApi } from '@/api'

const props = defineProps<{
  type: 'hot' | 'personalized' | 'global-hot'
  kbId?: string
  title?: string
  limit?: number
}>()

const emit = defineEmits<{
  (e: 'click', item: any): void
}>()

const loading = ref(false)
const recommendations = ref<any[]>([])

const title = props.title || (props.type === 'hot' ? '热门文档' : props.type === 'personalized' ? '为你推荐' : '全站热门')

const loadRecommendations = async () => {
  if (!props.kbId && (props.type === 'hot' || props.type === 'search')) {
    return
  }

  loading.value = true
  try {
    switch (props.type) {
      case 'hot':
        recommendations.value = await recommendationApi.getHot(props.kbId!, props.limit || 5)
        break
      case 'personalized':
        recommendations.value = await recommendationApi.getPersonalized(props.limit || 5)
        break
      case 'global-hot':
        recommendations.value = await recommendationApi.getGlobalHot(props.limit || 5)
        break
    }
  } catch (error) {
    console.error('加载推荐失败:', error)
  } finally {
    loading.value = false
  }
}

const handleClick = (item: any) => {
  emit('click', item)
}

const getRankClass = (index: number) => {
  if (index === 0) return 'gold'
  if (index === 1) return 'silver'
  if (index === 2) return 'bronze'
  return ''
}

const getFileTypeTag = (fileType: string) => {
  const typeMap: Record<string, string> = {
    pdf: 'danger',
    doc: 'primary',
    docx: 'primary',
    xls: 'success',
    xlsx: 'success',
    txt: 'info',
    md: 'warning'
  }
  return typeMap[fileType?.toLowerCase()] || 'info'
}

onMounted(() => {
  loadRecommendations()
})
</script>

<style scoped>
.recommendation-card {
  background: #fff;
  border-radius: 8px;
  padding: 16px;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.08);
}

.card-header {
  display: flex;
  align-items: center;
  gap: 8px;
  font-weight: 600;
  margin-bottom: 16px;
  color: #333;
}

.loading,
.empty {
  text-align: center;
  color: #999;
  padding: 20px 0;
  font-size: 14px;
}

.recommendations {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.recommendation-item {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px;
  border-radius: 6px;
  cursor: pointer;
  transition: background 0.2s;
}

.recommendation-item:hover {
  background: #f5f7fa;
}

.item-rank {
  width: 24px;
  height: 24px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  font-weight: 600;
  font-size: 12px;
  background: #e8e8e8;
  color: #666;
  flex-shrink: 0;
}

.item-rank.gold {
  background: linear-gradient(135deg, #ffd700, #ffb347);
  color: #fff;
}

.item-rank.silver {
  background: linear-gradient(135deg, #c0c0c0, #a0a0a0);
  color: #fff;
}

.item-rank.bronze {
  background: linear-gradient(135deg, #cd7f32, #b8860b);
  color: #fff;
}

.item-info {
  flex: 1;
  min-width: 0;
}

.item-name {
  font-size: 14px;
  color: #333;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.item-reason {
  font-size: 12px;
  color: #999;
  margin-top: 2px;
}
</style>
