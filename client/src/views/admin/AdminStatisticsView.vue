<template>
  <div class="statistics-view">
    <h1 class="page-title">问答统计</h1>

    <!-- 时间范围选择 -->
    <el-card class="filter-card">
      <el-radio-group v-model="timeRange" @change="handleTimeRangeChange">
        <el-radio-button label="7">最近7天</el-radio-button>
        <el-radio-button label="30">最近30天</el-radio-button>
        <el-radio-button label="90">最近90天</el-radio-button>
      </el-radio-group>
    </el-card>

    <!-- 统计卡片 -->
    <el-row :gutter="16" class="stats-row">
      <el-col :span="6">
        <el-card shadow="hover" class="stat-card">
          <div class="stat-icon question-icon">
            <el-icon><ChatLineRound /></el-icon>
          </div>
          <div class="stat-content">
            <div class="stat-value">{{ overview?.totalQuestions || 0 }}</div>
            <div class="stat-label">总问答数</div>
          </div>
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card shadow="hover" class="stat-card">
          <div class="stat-icon today-icon">
            <el-icon><Calendar /></el-icon>
          </div>
          <div class="stat-content">
            <div class="stat-value">{{ overview?.todayQuestions || 0 }}</div>
            <div class="stat-label">今日问答</div>
          </div>
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card shadow="hover" class="stat-card">
          <div class="stat-icon week-icon">
            <el-icon><TrendCharts /></el-icon>
          </div>
          <div class="stat-content">
            <div class="stat-value">{{ overview?.weekQuestions || 0 }}</div>
            <div class="stat-label">本周问答</div>
          </div>
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card shadow="hover" class="stat-card">
          <div class="stat-icon unanswered-icon">
            <el-icon><QuestionFilled /></el-icon>
          </div>
          <div class="stat-content">
            <div class="stat-value">{{ overview?.unansweredQuestions || 0 }}</div>
            <div class="stat-label">未解答</div>
          </div>
        </el-card>
      </el-col>
    </el-row>

    <!-- 趋势图表 -->
    <el-row :gutter="16" class="chart-row">
      <el-col :span="24">
        <el-card>
          <template #header>
            <div class="card-header">
              <span>问答趋势</span>
            </div>
          </template>
          <div ref="trendChartRef" class="chart-container"></div>
        </el-card>
      </el-col>
    </el-row>

    <!-- 排行榜 -->
    <el-row :gutter="16" class="rank-row">
      <el-col :span="12">
        <el-card>
          <template #header>
            <div class="card-header">
              <span>高频问题 Top5</span>
            </div>
          </template>
          <el-table :data="overview?.topQuestions || []" style="width: 100%">
            <el-table-column type="index" width="50" />
            <el-table-column prop="question" label="问题" show-overflow-tooltip />
            <el-table-column prop="count" label="次数" width="80" />
          </el-table>
        </el-card>
      </el-col>
      <el-col :span="12">
        <el-card>
          <template #header>
            <div class="card-header">
              <span>热门知识库 Top5</span>
            </div>
          </template>
          <el-table :data="overview?.topKnowledgeBases || []" style="width: 100%">
            <el-table-column type="index" width="50" />
            <el-table-column prop="kbName" label="知识库" show-overflow-tooltip />
            <el-table-column prop="count" label="问答数" width="80" />
          </el-table>
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted, onUnmounted, nextTick } from 'vue'
import { ElMessage } from 'element-plus'
import { ChatLineRound, Calendar, TrendCharts, QuestionFilled } from '@element-plus/icons-vue'
import { statisticsApi } from '@/api'
import * as echarts from 'echarts'

// 状态
const loading = ref(false)
const timeRange = ref('30')
const overview = ref<any>(null)
const trendChartRef = ref<HTMLElement>()
let trendChart: echarts.ECharts | null = null

// 加载统计数据
const loadStatistics = async () => {
  loading.value = true
  try {
    const days = parseInt(timeRange.value)
    const end = new Date().toISOString()
    const start = new Date(Date.now() - days * 24 * 60 * 60 * 1000).toISOString()

    overview.value = await statisticsApi.getOverview(start, end)
    nextTick(() => {
      initTrendChart()
    })
  } catch (error: any) {
    ElMessage.error(error.message || '获取统计数据失败')
  } finally {
    loading.value = false
  }
}

// 初始化趋势图
const initTrendChart = () => {
  if (!trendChartRef.value || !overview.value?.trendData) return

  if (trendChart) {
    trendChart.dispose()
  }

  trendChart = echarts.init(trendChartRef.value)

  const data = overview.value.trendData || []
  const dates = data.map((item: any) => item.date)
  const counts = data.map((item: any) => item.count)

  const option = {
    tooltip: {
      trigger: 'axis',
      axisPointer: { type: 'cross' }
    },
    grid: {
      left: '3%',
      right: '4%',
      bottom: '3%',
      containLabel: true
    },
    xAxis: {
      type: 'category',
      boundaryGap: false,
      data: dates,
      axisLabel: { rotate: 45 }
    },
    yAxis: {
      type: 'value',
      minInterval: 1
    },
    series: [{
      name: '问答数',
      type: 'line',
      smooth: true,
      data: counts,
      areaStyle: {
        color: {
          type: 'linear',
          x: 0, y: 0, x2: 0, y2: 1,
          colorStops: [
            { offset: 0, color: 'rgba(64, 158, 255, 0.3)' },
            { offset: 1, color: 'rgba(64, 158, 255, 0.05)' }
          ]
        }
      },
      itemStyle: { color: '#409EFF' },
      lineStyle: { width: 2 }
    }]
  }

  trendChart.setOption(option)
}

// 时间范围变更
const handleTimeRangeChange = () => {
  loadStatistics()
}

// 窗口大小变化时重新渲染图表
const handleResize = () => {
  trendChart?.resize()
}

onMounted(() => {
  loadStatistics()
  window.addEventListener('resize', handleResize)
})

onUnmounted(() => {
  window.removeEventListener('resize', handleResize)
  trendChart?.dispose()
})
</script>

<style scoped>
.statistics-view {
  padding: 20px;
}

.page-title {
  margin: 0 0 20px;
  font-size: 24px;
  font-weight: 600;
}

.filter-card {
  margin-bottom: 20px;
}

.stats-row {
  margin-bottom: 20px;
}

.stat-card {
  display: flex;
  align-items: center;
  padding: 20px;
}

.stat-icon {
  width: 60px;
  height: 60px;
  border-radius: 12px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 28px;
  margin-right: 16px;
}

.stat-icon.question-icon {
  background: #ecf5ff;
  color: #409eff;
}

.stat-icon.today-icon {
  background: #f0f9eb;
  color: #67c23a;
}

.stat-icon.week-icon {
  background: #fdf6ec;
  color: #e6a23c;
}

.stat-icon.unanswered-icon {
  background: #fef0f0;
  color: #f56c6c;
}

.stat-content {
  flex: 1;
}

.stat-value {
  font-size: 28px;
  font-weight: 600;
  color: #303133;
  line-height: 1.2;
}

.stat-label {
  font-size: 14px;
  color: #909399;
  margin-top: 4px;
}

.chart-row {
  margin-bottom: 20px;
}

.chart-container {
  height: 300px;
}

.card-header {
  font-weight: 600;
}

.rank-row {
  margin-bottom: 20px;
}
</style>
