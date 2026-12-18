<template>
  <div v-loading="loading">
    <el-card shadow="never" class="growth-hero-card" style="margin-bottom: 16px;">
      <template #header>
        <div class="growth-header">
          <div class="growth-header-title">
            <span class="growth-title-dot"></span>
            历史面试记录与能力成长曲线
            <el-tag
              v-if="isMockData"
              class="mock-badge"
              type="warning"
              effect="plain"
              size="small"
            >
              示例数据 · 后端未连通
            </el-tag>
          </div>
          <div class="growth-header-actions">
            <el-select v-model="roleFilter" placeholder="全部岗位" style="width: 220px;" @change="onFilterChange">
              <el-option label="全部岗位" value="" />
              <el-option label="Java 后端开发工程师" value="java-backend" />
              <el-option label="Web 前端开发工程师" value="web-frontend" />
              <el-option label="Python 算法工程师" value="python-algorithm" />
            </el-select>
            <el-button class="grad-btn" type="success" @click="goInterview">🎤 再练一场</el-button>
          </div>
        </div>
      </template>

      <!-- 折线对比图：综合分 + 五维分数，随时间变化 -->
      <div v-if="filtered.length === 0" style="padding: 16px 0;">
        <el-empty :description="roleFilter ? '该岗位还没有练习记录' : '还没有面试记录，完成第一场面试后这里会生成成长曲线'">
          <el-button type="primary" @click="goInterview">🎤 去练第一场</el-button>
        </el-empty>
      </div>
      <div v-else ref="lineRef" style="height: 360px;" />
    </el-card>

    <el-card shadow="never" class="panel-card">
      <template #header><b>历史记录列表</b></template>
      <el-empty v-if="filtered.length === 0" description="暂无历史记录，练完第一场就能在这里看到成长曲线">
        <el-button type="primary" @click="goInterview">🎤 去练一场</el-button>
      </el-empty>
      <el-table v-else :data="filtered" stripe>
        <el-table-column label="面试时间" min-width="150">
          <template #default="{ row }">{{ row.createdAt }}</template>
        </el-table-column>
        <el-table-column label="岗位" min-width="180">
          <template #default="{ row }">{{ row.roleName }}</template>
        </el-table-column>
        <el-table-column label="会话 ID" min-width="140">
          <template #default="{ row }">
            <el-text size="small" type="info">{{ row.sessionId }}</el-text>
          </template>
        </el-table-column>
        <el-table-column label="综合得分" width="160" sortable :sort-by="(row: ReportSummary) => row.overallScore">
          <template #default="{ row }">
            <div style="display: flex; align-items: center; gap: 8px;">
              <el-tag :type="scoreLevel(row.overallScore).type" effect="dark">{{ row.overallScore }}</el-tag>
              <el-tag :type="scoreLevel(row.overallScore).type" effect="plain" size="small">
                {{ scoreLevel(row.overallScore).label }}
              </el-tag>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="120">
          <template #default="{ row }">
            <el-button size="small" type="primary" link @click="openReport(row.sessionId)">
              查看报告
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import * as echarts from 'echarts'
import type { ReportSummary } from '../api/report'
import { listReports, reportDataSource } from '../api/report'

const router = useRouter()

const loading = ref(false)
const records = ref<ReportSummary[]>([])
const roleFilter = ref('')
const lineRef = ref<HTMLElement | null>(null)
let chart: echarts.ECharts | null = null

/** 是否正在展示本地示例数据（后端不可达时的降级结果），需在页面明确标识 */
const isMockData = computed(() => reportDataSource.value === 'mock')

/** 岗位筛选后的记录（按时间正序，供折线图使用） */
const filtered = computed(() => {
  const list = roleFilter.value
    ? records.value.filter((r) => r.roleCode === roleFilter.value)
    : records.value
  return [...list].sort((a, b) => a.createdAt.localeCompare(b.createdAt))
})

/** 折线系列：综合分 + 五个维度 */
const SERIES: Array<{ key: keyof ReportSummary['dimensions'] | 'overallScore'; label: string; color: string }> = [
  { key: 'overallScore', label: '综合得分', color: '#409eff' },
  { key: 'technicalAccuracy', label: '技术准确性', color: '#67c23a' },
  { key: 'knowledgeDepth', label: '知识深度', color: '#e6a23c' },
  { key: 'logicClarity', label: '逻辑清晰度', color: '#9b59b6' },
  { key: 'communication', label: '沟通表达', color: '#00b8d4' },
  { key: 'roleFit', label: '岗位匹配度', color: '#f56c6c' }
]

/** 分数等级徽章（优秀 ≥85 / 良好 70–84 / 待提升 <70） */
function scoreLevel(score: number): { label: string; type: 'success' | 'warning' | 'danger' } {
  if (score >= 85) return { label: '优秀', type: 'success' }
  if (score >= 70) return { label: '良好', type: 'warning' }
  return { label: '待提升', type: 'danger' }
}

function goInterview() {
  router.push('/interview')
}

async function renderChart() {
  await nextTick()
  if (!lineRef.value || filtered.value.length === 0) {
    chart?.dispose()
    chart = null
    return
  }
  if (chart && chart.getDom() !== lineRef.value) {
    chart.dispose()
    chart = null
  }
  if (!chart) chart = echarts.init(lineRef.value)
  chart.setOption({
    tooltip: { trigger: 'axis' },
    legend: { top: 0 },
    grid: { left: 40, right: 24, top: 40, bottom: 30 },
    xAxis: {
      type: 'category',
      data: filtered.value.map((r) => r.createdAt.slice(5, 16)),
      axisLabel: { fontSize: 11 }
    },
    yAxis: {
      type: 'value',
      min: 0,
      max: 100,
      name: '分数'
    },
    series: SERIES.map((s) => ({
      name: s.label,
      type: 'line',
      smooth: true,
      symbolSize: 6,
      lineStyle: { width: s.key === 'overallScore' ? 3 : 2 },
      itemStyle: { color: s.color },
      data: filtered.value.map((r) => (s.key === 'overallScore' ? r.overallScore : r.dimensions[s.key]))
    }))
  })
  chart.resize()
}

function openReport(sessionId: string) {
  router.push(`/report/${sessionId}`)
}

/** 岗位筛选变化：等 v-if 渲染出图表容器后再画，空数据时 renderChart 会释放旧实例 */
async function onFilterChange() {
  await nextTick()
  renderChart()
}

function onResize() {
  chart?.resize()
}

onMounted(async () => {
  window.addEventListener('resize', onResize)
  loading.value = true
  try {
    records.value = await listReports()
  } finally {
    loading.value = false
  }
  await nextTick()
  renderChart()
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', onResize)
  chart?.dispose()
  chart = null
})
</script>

<style scoped>
/* 日系编辑杂志风成长曲线卡片 */
.growth-hero-card {
  border-radius: 6px;
  border: 1px solid var(--paper-border);
  border-top: 3px solid var(--cobalt);
  background: var(--paper-pure);
}
.growth-hero-card :deep(.el-card__header) {
  background: var(--paper-card);
  border-bottom: 1px solid var(--paper-border);
}
.growth-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}
.growth-header-title {
  display: flex;
  align-items: center;
  gap: 10px;
  font-family: var(--font-serif);
  font-size: 18px;
  font-weight: 900;
  color: var(--ink-primary);
}
.growth-title-dot {
  width: 4px;
  height: 20px;
  border-radius: 2px;
  background: var(--cobalt);
}
.mock-badge {
  font-family: var(--font-sans, system-ui, -apple-system, "Microsoft YaHei", sans-serif);
  font-weight: 600;
  letter-spacing: 0.02em;
}
.growth-header-actions {
  display: flex;
  align-items: center;
  gap: 12px;
}
.panel-card {
  border-radius: 6px;
  border: 1px solid var(--paper-border);
  background: var(--paper-pure);
}
.grad-btn {
  background: var(--cobalt) !important;
  border-color: var(--cobalt) !important;
  color: #F8F6F0 !important;
  border-radius: 4px;
}
.grad-btn:hover {
  background: var(--cobalt-dark) !important;
}

/* 打印 / 导出 PDF：隐藏筛选与操作按钮，只保留曲线与记录表
   （此前的 no-print 类定义在 ReportView 的 scoped 样式里，对本组件不生效，故在此单独声明） */
@media print {
  .growth-header-actions {
    display: none !important;
  }
}
</style>
