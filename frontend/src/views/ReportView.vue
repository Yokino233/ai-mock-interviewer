<template>
  <div v-loading="loading">
    <!-- 加载失败 / 未找到 -->
    <el-result v-if="error" icon="error" :title="error">
      <template #extra>
        <el-button type="primary" @click="load">重新加载</el-button>
        <el-button @click="goGrowth">去成长曲线看看</el-button>
      </template>
    </el-result>

    <template v-else-if="report">
      <!-- 总评头卡 -->
      <el-card shadow="never" style="margin-bottom: 16px;">
        <div style="display: flex; align-items: center; justify-content: space-between; flex-wrap: wrap; gap: 16px;">
          <div>
            <div style="display: flex; align-items: center; gap: 10px;">
              <h2 style="margin: 0;">{{ report.roleName }} · 评估报告</h2>
              <el-tag type="info" effect="plain">{{ report.sessionId }}</el-tag>
            </div>
            <div style="color: #909399; font-size: 13px; margin-top: 6px;">
              面试时间：{{ report.createdAt }}
            </div>
          </div>
          <div style="display: flex; align-items: center; gap: 20px;">
            <div v-for="item in dimensionTags" :key="item.key" style="text-align: center;">
              <div style="font-size: 20px; font-weight: 700; color: #303133;">
                {{ report.dimensions[item.key] }}
              </div>
              <div style="font-size: 12px; color: #909399;">{{ item.label }}</div>
            </div>
            <el-divider direction="vertical" style="height: 56px;" />
            <div style="text-align: center;">
              <div style="font-size: 44px; font-weight: 800; line-height: 1;" :style="{ color: scoreColor(report.overallScore) }">
                {{ report.overallScore }}
              </div>
              <div style="font-size: 12px; color: #909399;">综合得分</div>
            </div>
          </div>
        </div>
      </el-card>

      <el-row :gutter="16" style="margin-bottom: 16px;">
        <!-- 五维雷达图 -->
        <el-col :xs="24" :md="13">
          <el-card shadow="never" style="height: 100%;">
            <template #header>
              <b>五维能力雷达</b>
              <span style="font-size: 12px; color: #909399; margin-left: 8px;">满分 100</span>
            </template>
            <div ref="radarRef" style="height: 340px;" />
          </el-card>
        </el-col>

        <!-- 语音表现卡片 -->
        <el-col :xs="24" :md="11">
          <el-card shadow="never" style="height: 100%;">
            <template #header>
              <b>语音表现</b>
              <span style="font-size: 12px; color: #909399; margin-left: 8px;">VoiceFeatureAnalyzer 词级时间戳统计</span>
            </template>
            <el-row :gutter="12">
              <el-col :span="12" v-for="m in voiceStats" :key="m.label" style="margin-bottom: 12px;">
                <div style="background: #f5f7fa; border-radius: 8px; padding: 12px; text-align: center;">
                  <div style="font-size: 22px; font-weight: 700; color: #303133;">{{ m.value }}</div>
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

      <!-- 优点 / 不足 / 建议 -->
      <el-row :gutter="16" style="margin-bottom: 16px;">
        <el-col :xs="24" :md="8">
          <el-card shadow="never">
            <template #header><b>💪 亮点</b></template>
            <ul style="margin: 0; padding-left: 18px; color: #606266;">
              <li v-for="(s, i) in report.strengths" :key="i" style="margin-bottom: 8px;">{{ s }}</li>
            </ul>
          </el-card>
        </el-col>
        <el-col :xs="24" :md="8">
          <el-card shadow="never">
            <template #header><b>⚠️ 待改进</b></template>
            <ul style="margin: 0; padding-left: 18px; color: #606266;">
              <li v-for="(w, i) in report.weaknesses" :key="i" style="margin-bottom: 8px;">{{ w }}</li>
            </ul>
          </el-card>
        </el-col>
        <el-col :xs="24" :md="8">
          <el-card shadow="never">
            <template #header><b>📌 提升建议</b></template>
            <ul style="margin: 0; padding-left: 18px; color: #606266;">
              <li v-for="(g, i) in report.suggestions" :key="i" style="margin-bottom: 8px;">{{ g }}</li>
            </ul>
          </el-card>
        </el-col>
      </el-row>

      <!-- 逐题复盘 + RAG 考点溯源 -->
      <el-card shadow="never">
        <template #header>
          <b>逐题复盘与 RAG 考点溯源</b>
          <span style="font-size: 12px; color: #909399; margin-left: 8px;">
            共 {{ report.questionReviews.length }} 题
          </span>
        </template>
        <div
          v-for="(review, i) in report.questionReviews"
          :key="i"
          style="border: 1px solid #ebeef5; border-radius: 8px; padding: 16px; margin-bottom: 16px;"
        >
          <div style="display: flex; justify-content: space-between; align-items: flex-start; gap: 12px;">
            <div style="font-weight: 600; color: #303133;">
              <span style="color: #909399; margin-right: 6px;">Q{{ i + 1 }}</span>{{ review.question }}
            </div>
            <el-tag :type="reviewScoreType(review.score)" effect="dark" style="flex-shrink: 0;">
              {{ review.score }} 分
            </el-tag>
          </div>
          <div style="background: #f5f7fa; border-radius: 6px; padding: 10px 12px; margin: 10px 0; font-size: 13px; color: #606266;">
            <b style="color: #303133;">我的回答：</b>{{ review.userAnswer }}
          </div>
          <div style="font-size: 13px; color: #606266; margin-bottom: 10px;">
            <b style="color: #303133;">AI 点评：</b>{{ review.feedback }}
          </div>
          <div v-if="review.ragSources.length" style="border-left: 3px solid #409eff; background: #ecf5ff; border-radius: 0 6px 6px 0; padding: 8px 12px;">
            <div style="font-size: 12px; color: #909399; margin-bottom: 4px;">📚 RAG 命中的本地考点</div>
            <div v-for="(src, j) in review.ragSources" :key="j" style="font-size: 13px;">
              <div style="font-weight: 600; color: #409eff;">{{ src.docName }}</div>
              <div style="color: #606266; margin-top: 2px;">{{ src.snippet }}</div>
            </div>
          </div>
        </div>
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
let chart: echarts.ECharts | null = null

/** 维度中文标签（与雷达图 indicator 顺序一致） */
const dimensionTags: Array<{ key: keyof DimensionScores; label: string }> = [
  { key: 'technicalAccuracy', label: '技术准确性' },
  { key: 'knowledgeDepth', label: '知识深度' },
  { key: 'logicClarity', label: '逻辑清晰度' },
  { key: 'communication', label: '沟通表达' },
  { key: 'roleFit', label: '岗位匹配度' }
]

const voiceStats = computed(() => [
  { label: '回答总时长（秒）', value: report.value?.voiceMetrics.totalDurationSec ?? 0 },
  { label: '语速（字/分钟）', value: report.value?.voiceMetrics.speechRateCharsPerMin ?? 0 },
  { label: '长停顿（>2s）', value: report.value?.voiceMetrics.longPauseCount ?? 0 },
  { label: '口头禅次数', value: report.value?.voiceMetrics.fillerWordCount ?? 0 }
])

function scoreColor(score: number) {
  if (score >= 85) return '#67c23a'
  if (score >= 70) return '#e6a23c'
  return '#f56c6c'
}

function reviewScoreType(score: number): 'success' | 'warning' | 'danger' {
  if (score >= 85) return 'success'
  if (score >= 70) return 'warning'
  return 'danger'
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

async function load() {
  const sessionId = String(route.params.sessionId || 'sess-demo-001')
  loading.value = true
  error.value = ''
  try {
    report.value = await getReport(sessionId)
    // 数据到达后初始化/更新雷达图（等待 DOM 渲染）
    await new Promise((r) => setTimeout(r, 0))
    renderRadar()
  } catch (e) {
    report.value = null
    error.value = `未找到面试记录「${sessionId}」，请确认地址或从成长曲线进入。`
  } finally {
    loading.value = false
  }
}

function goGrowth() {
  router.push('/growth')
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
