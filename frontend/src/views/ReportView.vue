<template>
  <div v-loading="loading">
    <!-- 加载失败 / 未找到 -->
    <el-result v-if="error" icon="error" :title="error">
      <template #extra>
        <el-button type="primary" @click="load">重新加载</el-button>
        <el-button type="success" @click="goInterview">🎤 再练一场</el-button>
      </template>
    </el-result>

    <template v-else-if="report">
      <!-- 顶部：总分卡片 + 等级徽章 + 岗位标签 -->
      <el-card shadow="never" style="margin-bottom: 16px;">
        <div style="display: flex; align-items: center; justify-content: space-between; flex-wrap: wrap; gap: 16px;">
          <div style="display: flex; align-items: center; gap: 12px;">
            <span style="font-size: 52px; font-weight: 800; line-height: 1;" :style="{ color: scoreColor(report.overallScore) }">
              {{ report.overallScore }}
            </span>
            <div style="display: flex; flex-direction: column; gap: 4px;">
              <span style="color: #909399; font-size: 12px;">综合得分 / 100</span>
              <el-tag :type="scoreLevel(report.overallScore).type" effect="dark" size="large" style="width: fit-content;">
                {{ scoreLevel(report.overallScore).label }}
              </el-tag>
            </div>
          </div>
          <div style="display: flex; align-items: center; gap: 12px; flex-wrap: wrap;">
            <el-tag type="primary" effect="dark" size="large" round>{{ report.roleName }}</el-tag>
            <el-tag type="info" effect="plain">{{ report.roleCode }}</el-tag>
            <span style="color: #909399; font-size: 13px;">
              会话 {{ report.sessionId }} · {{ report.createdAt }}
            </span>
            <el-button type="success" @click="goInterview">🎤 再练一场</el-button>
          </div>
        </div>
      </el-card>

      <el-row :gutter="16" style="margin-bottom: 16px;">
        <!-- 左侧：ECharts 五维能力雷达图 -->
        <el-col :xs="24" :md="13">
          <el-card shadow="never" style="height: 100%;">
            <template #header>
              <b>五维能力雷达</b>
              <span style="font-size: 12px; color: #909399; margin-left: 8px;">满分 100</span>
            </template>
            <div ref="radarRef" style="height: 340px;" />
          </el-card>
        </el-col>

        <!-- 右侧：语音表现卡片（语速/停顿/口头禅/最长停顿） -->
        <el-col :xs="24" :md="11">
          <el-card shadow="never" style="height: 100%;">
            <template #header>
              <b>语音表现</b>
              <span style="font-size: 12px; color: #909399; margin-left: 8px;">
                总时长 {{ report.voiceMetrics.totalDurationSec }} 秒 · VoiceFeatureAnalyzer 词级时间戳
              </span>
            </template>
            <el-row :gutter="12">
              <el-col :span="6" v-for="m in voiceStats" :key="m.label" style="margin-bottom: 12px;">
                <div style="background: #f5f7fa; border-radius: 8px; padding: 14px 6px; text-align: center;">
                  <div style="font-size: 15px;">{{ m.icon }}</div>
                  <div style="font-size: 20px; font-weight: 700; color: #303133; margin-top: 4px;">
                    {{ m.value }}<span style="font-size: 12px; color: #909399; font-weight: 400;">{{ m.unit }}</span>
                  </div>
                  <div style="font-size: 12px; color: #909399; margin-top: 2px;">{{ m.label }}</div>
                </div>
              </el-col>
            </el-row>
            <div style="margin-bottom: 10px;">
              <span style="font-size: 13px; color: #606266; font-weight: 600;">口头禅明细：</span>
              <el-tag
                v-for="(count, word) in report.voiceMetrics.fillerWordsDetail"
                :key="word"
                type="warning"
                effect="plain"
                style="margin: 0 6px 6px 0;"
              >
                “{{ word }}” × {{ count }}
              </el-tag>
            </div>
            <el-alert type="info" :closable="false" :title="report.voiceMetrics.fluencySummary" />
          </el-card>
        </el-col>
      </el-row>

      <!-- 下方：逐题复盘折叠面板（含命中考点标签和改进建议） -->
      <el-card shadow="never">
        <template #header>
          <b>逐题复盘</b>
          <span style="font-size: 12px; color: #909399; margin-left: 8px;">
            共 {{ report.questionReviews.length }} 题，点击展开查看命中考点与改进建议
          </span>
        </template>
        <el-collapse v-model="activeReviews">
          <el-collapse-item
            v-for="(review, i) in report.questionReviews"
            :key="i"
            :name="String(i)"
          >
            <template #title>
              <div style="display: flex; align-items: center; gap: 10px; flex: 1;">
                <span style="color: #909399; font-size: 13px;">Q{{ i + 1 }}</span>
                <span style="font-weight: 600; color: #303133; overflow: hidden; text-overflow: ellipsis; white-space: nowrap;">
                  {{ review.question }}
                </span>
                <el-tag :type="scoreLevel(review.score).type" effect="dark" size="small" style="margin-left: auto; flex-shrink: 0;">
                  {{ review.score }} 分 · {{ scoreLevel(review.score).label }}
                </el-tag>
              </div>
            </template>

            <!-- 我的回答 -->
            <div style="background: #f5f7fa; border-radius: 6px; padding: 10px 12px; margin-bottom: 12px; font-size: 13px; color: #606266;">
              <b style="color: #303133;">我的回答：</b>{{ review.userAnswer }}
            </div>

            <!-- 命中考点标签 -->
            <div v-if="review.ragSources.length" style="margin-bottom: 12px;">
              <div style="font-size: 13px; font-weight: 600; color: #303133; margin-bottom: 8px;">
                📚 命中考点标签
              </div>
              <div style="display: flex; flex-wrap: wrap; gap: 8px;">
                <el-tag
                  v-for="(src, j) in review.ragSources"
                  :key="j"
                  type="primary"
                  effect="light"
                >
                  {{ src.docName }}
                </el-tag>
              </div>
              <div
                v-for="(src, j) in review.ragSources"
                :key="'snippet-' + j"
                style="border-left: 3px solid #409eff; background: #ecf5ff; border-radius: 0 6px 6px 0; padding: 8px 12px; margin-top: 8px; font-size: 13px; color: #606266;"
              >
                {{ src.snippet }}
              </div>
            </div>

            <!-- 改进建议 -->
            <div style="border: 1px solid #fde2e2; background: #fef0f0; border-radius: 6px; padding: 10px 12px; font-size: 13px;">
              <b style="color: #f56c6c;">💡 改进建议：</b>
              <span style="color: #606266;">{{ review.feedback }}</span>
            </div>
          </el-collapse-item>

          <!-- 整体提升建议 -->
          <el-collapse-item v-if="report.suggestions.length" name="suggestions">
            <template #title>
              <div style="display: flex; align-items: center; gap: 10px;">
                <span style="font-weight: 600; color: #303133;">📌 整体提升建议</span>
                <span style="color: #909399; font-size: 12px;">{{ report.suggestions.length }} 条</span>
              </div>
            </template>
            <ul style="margin: 0; padding-left: 18px; color: #606266; font-size: 13px;">
              <li v-for="(g, i) in report.suggestions" :key="i" style="margin-bottom: 8px;">{{ g }}</li>
            </ul>
          </el-collapse-item>
        </el-collapse>
      </el-card>
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import * as echarts from 'echarts'
import type { InterviewReport, DimensionScores } from '../api/report'
import { getReport } from '../api/report'

const route = useRoute()
const router = useRouter()

const loading = ref(false)
const error = ref('')
const report = ref<InterviewReport | null>(null)
const radarRef = ref<HTMLElement | null>(null)
/** 折叠面板：默认展开第一题 */
const activeReviews = ref<string[]>(['0'])
let chart: echarts.ECharts | null = null

/** 维度中文标签（与雷达图 indicator 顺序一致） */
const dimensionTags: Array<{ key: keyof DimensionScores; label: string }> = [
  { key: 'technicalAccuracy', label: '技术准确性' },
  { key: 'knowledgeDepth', label: '知识深度' },
  { key: 'logicClarity', label: '逻辑清晰度' },
  { key: 'communication', label: '沟通表达' },
  { key: 'roleFit', label: '岗位匹配度' }
]

/** 语音表现四项统计（语速/长停顿/口头禅/最长停顿） */
const voiceStats = computed(() => {
  const maxPauseMs = report.value?.voiceMetrics.maxPauseMs
  return [
    { icon: '💬', label: '语速', value: report.value?.voiceMetrics.speechRateCharsPerMin ?? 0, unit: '字/分钟' },
    { icon: '⏸️', label: '长停顿（>2s）', value: report.value?.voiceMetrics.longPauseCount ?? 0, unit: '次' },
    { icon: '🗣️', label: '口头禅', value: report.value?.voiceMetrics.fillerWordCount ?? 0, unit: '次' },
    {
      icon: '⏱️',
      label: '最长单次停顿',
      value: maxPauseMs != null ? (maxPauseMs / 1000).toFixed(1) : '—',
      unit: maxPauseMs != null ? 's' : ''
    }
  ]
})

/** 分数等级徽章（优秀 ≥85 / 良好 70–84 / 待提升 <70） */
function scoreLevel(score: number): { label: string; type: 'success' | 'warning' | 'danger' } {
  if (score >= 85) return { label: '优秀', type: 'success' }
  if (score >= 70) return { label: '良好', type: 'warning' }
  return { label: '待提升', type: 'danger' }
}

function scoreColor(score: number) {
  if (score >= 85) return '#67c23a'
  if (score >= 70) return '#e6a23c'
  return '#f56c6c'
}

function renderRadar() {
  if (!radarRef.value || !report.value) return
  if (!chart) chart = echarts.init(radarRef.value)
  chart.setOption({
    tooltip: { trigger: 'item' },
    radar: {
      indicator: dimensionTags.map((d) => ({ name: d.label, max: 100 })),
      radius: '68%',
      axisName: { color: '#606266', fontSize: 13 },
      splitArea: { areaStyle: { color: ['#ffffff', '#f5f7fa'] } }
    },
    series: [
      {
        type: 'radar',
        data: [
          {
            value: dimensionTags.map((d) => report.value!.dimensions[d.key]),
            name: '本次得分',
            symbolSize: 5,
            lineStyle: { color: '#409eff', width: 2 },
            itemStyle: { color: '#409eff' },
            areaStyle: { color: 'rgba(64, 158, 255, 0.25)' }
          }
        ]
      }
    ]
  })
}

function onResize() {
  chart?.resize()
}

function goInterview() {
  router.push('/interview')
}

async function load() {
  const sessionId = String(route.params.sessionId || 'demo')
  loading.value = true
  error.value = ''
  try {
    report.value = await getReport(sessionId)
    activeReviews.value = report.value.questionReviews.length ? ['0'] : []
    await new Promise((r) => setTimeout(r, 0))
    renderRadar()
  } catch (e) {
    report.value = null
    error.value = e instanceof Error ? e.message : `未找到面试记录「${sessionId}」`
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  window.addEventListener('resize', onResize)
  load()
})

watch(() => route.params.sessionId, load)

onBeforeUnmount(() => {
  window.removeEventListener('resize', onResize)
  chart?.dispose()
  chart = null
})
</script>
