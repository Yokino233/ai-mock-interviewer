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
      <!-- 顶部：总分卡片（深蓝科技感 hero）+ 等级徽章 + 岗位标签 -->
      <div class="report-hero" style="margin-bottom: 16px;">
        <div class="hero-left">
          <div class="hero-score-row">
            <span class="hero-score" :style="{ color: heroScoreColor(report.overallScore) }">
              {{ report.overallScore }}
            </span>
            <div class="hero-score-meta">
              <span class="hero-score-caption">综合得分 / 100</span>
              <el-tag :type="scoreLevel(report.overallScore).type" effect="dark" size="large" class="hero-level">
                {{ scoreLevel(report.overallScore).label }}
              </el-tag>
            </div>
          </div>
          <div class="hero-title">{{ report.roleName }} · 面试评估报告</div>
          <div class="hero-sub">
            会话 {{ report.sessionId }} · {{ report.createdAt }}
          </div>
        </div>

        <div class="hero-right">
          <span class="hero-pill">岗位：{{ report.roleName }}</span>
          <span class="hero-pill">方向：{{ report.roleCode }}</span>
          <div class="hero-actions no-print">
            <el-button class="grad-btn" type="success" @click="goInterview">🎤 再练一场</el-button>
            <el-button class="ghost-btn" @click="printReport">🖨️ 导出 / 打印报告（PDF）</el-button>
          </div>
        </div>
      </div>

      <el-row :gutter="16" style="margin-bottom: 16px;">
        <!-- 左侧：ECharts 五维能力雷达图 -->
        <el-col :xs="24" :md="13">
          <el-card shadow="never" class="panel-card" style="height: 100%;">
            <template #header>
              <b>五维能力雷达</b>
              <span style="font-size: 12px; color: #94a3b8; margin-left: 8px;">满分 100</span>
            </template>
            <div ref="radarRef" style="height: 340px;" />
          </el-card>
        </el-col>

        <!-- 右侧：语音表现卡片（语速/停顿/口头禅/最长停顿） -->
        <el-col :xs="24" :md="11">
          <el-card shadow="never" class="panel-card" style="height: 100%;">
            <template #header>
              <b>语音表现</b>
              <span style="font-size: 12px; color: #94a3b8; margin-left: 8px;">
                总时长 {{ report.voiceMetrics.totalDurationSec }} 秒 · 词级时间戳统计
              </span>
            </template>
            <el-row :gutter="12">
              <el-col :span="6" v-for="m in voiceStats" :key="m.label" style="margin-bottom: 12px;">
                <div class="voice-tile">
                  <div style="font-size: 15px;">{{ m.icon }}</div>
                  <div class="voice-value">
                    {{ m.value }}<span class="voice-unit">{{ m.unit }}</span>
                  </div>
                  <div class="voice-label">{{ m.label }}</div>
                </div>
              </el-col>
            </el-row>
            <div style="margin-bottom: 10px;">
              <span style="font-size: 13px; color: #475569; font-weight: 600;">口头禅明细：</span>
              <template v-if="Object.keys(report.voiceMetrics.fillerWordsDetail || {}).length > 0">
                <el-tag
                  v-for="(count, word) in report.voiceMetrics.fillerWordsDetail"
                  :key="word"
                  type="warning"
                  effect="plain"
                  style="margin: 0 6px 6px 0;"
                >
                  “{{ word }}” × {{ count }}
                </el-tag>
              </template>
              <el-tag v-else type="success" effect="plain">未检测到高频口头禅，表达干练！</el-tag>
            </div>
            <el-alert type="info" :closable="false">
              <div style="white-space: pre-line; line-height: 1.75; font-size: 13px;">{{ report.voiceMetrics.fluencySummary }}</div>
            </el-alert>
          </el-card>
        </el-col>
      </el-row>

      <!-- 核心优势与待改进点 -->
      <el-row :gutter="16" style="margin-bottom: 16px;" v-if="report.strengths.length || report.weaknesses.length">
        <el-col :xs="24" :md="12">
          <el-card shadow="never" class="panel-card" style="height: 100%;">
            <template #header>
              <b style="color: #059669;">✨ 核心优势</b>
            </template>
            <ul style="margin: 0; padding-left: 18px; color: #334155; font-size: 13.5px; line-height: 1.75;">
              <li v-for="(s, idx) in report.strengths" :key="idx">{{ s }}</li>
            </ul>
          </el-card>
        </el-col>
        <el-col :xs="24" :md="12">
          <el-card shadow="never" class="panel-card" style="height: 100%;">
            <template #header>
              <b style="color: #d97706;">🎯 待改进点</b>
            </template>
            <ul style="margin: 0; padding-left: 18px; color: #334155; font-size: 13.5px; line-height: 1.75;">
              <li v-for="(w, idx) in report.weaknesses" :key="idx">{{ w }}</li>
            </ul>
          </el-card>
        </el-col>
      </el-row>

      <!-- 下方：逐题复盘折叠面板（含命中考点标签和改进建议） -->
      <el-card shadow="never" class="panel-card">
        <template #header>
          <b>逐题复盘</b>
          <span style="font-size: 12px; color: #94a3b8; margin-left: 8px;">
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
                <span style="color: #94a3b8; font-size: 13px;">Q{{ i + 1 }}</span>
                <span style="font-weight: 600; color: #0f172a; overflow: hidden; text-overflow: ellipsis; white-space: nowrap;">
                  {{ review.question }}
                </span>
                <el-tag :type="scoreLevel(review.score).type" effect="dark" size="small" style="margin-left: auto; flex-shrink: 0;">
                  {{ review.score }} 分 · {{ scoreLevel(review.score).label }}
                </el-tag>
              </div>
            </template>

            <!-- 我的回答 -->
            <div style="background: #f8fafc; border-radius: 10px; padding: 10px 12px; margin-bottom: 12px; font-size: 13px; color: #475569;">
              <b style="color: #0f172a;">我的回答：</b>{{ review.userAnswer }}
            </div>

            <!-- 命中考点标签 -->
            <div v-if="review.ragSources.length" style="margin-bottom: 12px;">
              <div style="font-size: 13px; font-weight: 600; color: #0f172a; margin-bottom: 8px;">
                📚 命中考点标签
              </div>
              <div style="display: flex; flex-wrap: wrap; gap: 8px;">
                <el-tag
                  v-for="(src, j) in review.ragSources"
                  :key="j"
                  effect="light"
                  style="background: rgba(37, 99, 235, 0.1); border-color: rgba(37, 99, 235, 0.3); color: #1d4ed8;"
                >
                  {{ src.docName }}
                </el-tag>
              </div>
              <div
                v-for="(src, j) in review.ragSources"
                :key="'snippet-' + j"
                style="border-left: 3px solid #2563eb; background: #eff6ff; border-radius: 0 10px 10px 0; padding: 8px 12px; margin-top: 8px; font-size: 13px; color: #475569;"
              >
                {{ src.snippet }}
              </div>
            </div>

            <!-- 改进建议 -->
            <div style="border: 1px solid #fecaca; background: #fef2f2; border-radius: 10px; padding: 10px 12px; font-size: 13px;">
              <b style="color: #dc2626;">💡 改进建议：</b>
              <span style="color: #475569;">{{ review.feedback }}</span>
            </div>
          </el-collapse-item>

          <!-- 整体提升建议 -->
          <el-collapse-item v-if="report.suggestions.length" name="suggestions">
            <template #title>
              <div style="display: flex; align-items: center; gap: 10px;">
                <span style="font-weight: 600; color: #0f172a;">📌 整体提升建议</span>
                <span style="color: #94a3b8; font-size: 12px;">{{ report.suggestions.length }} 条</span>
              </div>
            </template>
            <ul style="margin: 0; padding-left: 18px; color: #475569; font-size: 13px;">
              <li v-for="(g, i) in report.suggestions" :key="i" style="margin-bottom: 8px;">{{ g }}</li>
            </ul>
          </el-collapse-item>
        </el-collapse>
      </el-card>
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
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

/** 浅色铜版纸底上的分数颜色：优秀群青、良好深琥珀、待提升朱砂红 */
function heroScoreColor(score: number) {
  if (score >= 85) return '#1D4ED8'
  if (score >= 70) return '#B45309'
  return '#B91C1C'
}

async function renderRadar() {
  await nextTick()
  if (!radarRef.value || !report.value) return
  if (chart && chart.getDom() !== radarRef.value) {
    chart.dispose()
    chart = null
  }
  if (!chart) chart = echarts.init(radarRef.value)
  chart.setOption({
    tooltip: { trigger: 'item' },
    radar: {
      indicator: dimensionTags.map((d) => ({ name: d.label, max: 100 })),
      radius: '68%',
      axisName: { color: '#475569', fontSize: 13 },
      splitArea: { areaStyle: { color: ['#ffffff', '#f8fafc'] } }
    },
    series: [
      {
        type: 'radar',
        data: [
          {
            value: dimensionTags.map((d) => report.value!.dimensions[d.key]),
            name: '本次得分',
            symbolSize: 5,
            lineStyle: { color: '#2563eb', width: 2 },
            itemStyle: { color: '#2563eb' },
            areaStyle: { color: 'rgba(37, 99, 235, 0.22)' }
          }
        ]
      }
    ]
  })
  chart.resize()
}

function onResize() {
  chart?.resize()
}

function goInterview() {
  router.push('/interview')
}

/** 打印前暂存的折叠状态（打印结束后恢复） */
let reviewsBeforePrint: string[] | null = null

/** 打印前展开全部复盘与整体建议，避免只导出默认展开的第一题 */
function expandAllForPrint() {
  if (!report.value) return
  reviewsBeforePrint = [...activeReviews.value]
  const all = report.value.questionReviews.map((_, i) => String(i))
  if (report.value.suggestions.length) all.push('suggestions')
  activeReviews.value = all
}

/** 打印结束后恢复原来的折叠状态 */
function restoreAfterPrint() {
  if (reviewsBeforePrint) {
    activeReviews.value = reviewsBeforePrint
    reviewsBeforePrint = null
  }
  chart?.resize()
}

/** 导出 / 打印报告：展开所有复盘项后调起浏览器打印，另存为 PDF 即可 */
async function printReport() {
  if (!report.value) return
  expandAllForPrint()
  await nextTick()
  chart?.resize()
  window.print()
}

async function load() {
  const sessionId = String(route.params.sessionId || 'demo')
  loading.value = true
  error.value = ''
  try {
    report.value = await getReport(sessionId)
    activeReviews.value = report.value.questionReviews.length ? ['0'] : []
    await renderRadar()
  } catch (e) {
    report.value = null
    error.value = e instanceof Error ? e.message : `未找到面试记录「${sessionId}」`
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  window.addEventListener('resize', onResize)
  window.addEventListener('beforeprint', expandAllForPrint)
  window.addEventListener('afterprint', restoreAfterPrint)
  load()
})

watch(() => route.params.sessionId, load)

onBeforeUnmount(() => {
  window.removeEventListener('resize', onResize)
  window.removeEventListener('beforeprint', expandAllForPrint)
  window.removeEventListener('afterprint', restoreAfterPrint)
  chart?.dispose()
  chart = null
})
</script>

<style scoped>
/* 日系编辑杂志风评估报告总分卷首卡（全浅色铜版纸 + 群青点缀 + 思源宋体 Heavy） */
.report-hero {
  border-radius: 6px;
  background: var(--paper-pure);
  border: 1px solid var(--paper-border);
  border-top: 3px solid var(--cobalt);
  color: var(--ink-primary);
  padding: 28px 34px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 20px;
}
.hero-left {
  position: relative;
}
.hero-score-row {
  display: flex;
  align-items: baseline;
  gap: 14px;
}
.hero-score {
  font-family: var(--font-serif);
  font-size: 62px;
  font-weight: 900;
  line-height: 1;
  letter-spacing: -0.02em;
}
.hero-score-meta {
  display: flex;
  flex-direction: column;
  gap: 6px;
}
.hero-score-caption {
  font-size: 12px;
  color: var(--ink-muted);
  letter-spacing: 0.08em;
}
.hero-level {
  width: fit-content;
}
.hero-title {
  font-family: var(--font-serif);
  margin-top: 12px;
  font-size: 21px;
  font-weight: 900;
  color: var(--ink-primary);
}
.hero-sub {
  margin-top: 4px;
  font-size: 12.5px;
  color: var(--ink-muted);
}
.hero-right {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 8px;
}
.hero-pill {
  border-radius: 3px;
  padding: 4px 12px;
  font-size: 12px;
  color: var(--cobalt);
  background: var(--cobalt-soft);
  border: 1px solid var(--cobalt-border);
  font-weight: 600;
}
.hero-actions {
  display: flex;
  gap: 10px;
  margin-top: 8px;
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
.ghost-btn {
  background: var(--paper-pure);
  border: 1px solid var(--paper-rule);
  color: var(--ink-primary);
  border-radius: 4px;
}
.ghost-btn:hover {
  border-color: var(--cobalt);
  color: var(--cobalt);
  background: var(--cobalt-soft);
}
.panel-card {
  border-radius: 6px;
  border: 1px solid var(--paper-border);
  background: var(--paper-pure);
}
.voice-tile {
  background: var(--paper-card);
  border: 1px solid var(--paper-border);
  border-radius: 6px;
  padding: 14px 6px;
  text-align: center;
}
.voice-value {
  font-family: var(--font-serif);
  font-size: 22px;
  font-weight: 900;
  color: var(--ink-primary);
  margin-top: 4px;
}
.voice-unit {
  font-family: var(--font-sans);
  font-size: 11.5px;
  color: var(--ink-muted);
  font-weight: 400;
  margin-left: 2px;
}
.voice-label {
  font-size: 12px;
  color: var(--ink-secondary);
  margin-top: 3px;
}
</style>

<!-- 打印样式（全局生效，用于隐藏顶栏与按钮，导出干净 PDF） -->
<style>
@page {
  margin: 12mm;
}
@media print {
  html,
  body {
    -webkit-print-color-adjust: exact;
    print-color-adjust: exact;
  }
  .app-header,
  .no-print {
    display: none !important;
  }
  .app-main {
    max-width: 100%;
    padding: 0;
  }
  /* 折叠面板在打印时强制展开，保证复盘题（包括未手动点开的）都能导出 */
  .el-collapse-item__wrap {
    display: block !important;
    height: auto !important;
    overflow: visible !important;
  }
  .el-collapse-item__arrow {
    display: none !important;
  }
  .report-hero {
    background: #ffffff !important;
    color: #0f172a !important;
    box-shadow: none !important;
    border: 1px solid #cbd5e1;
  }
  .report-hero::before {
    display: none;
  }
  .hero-title,
  .hero-sub,
  .report-hero .hero-score {
    color: #0f172a !important;
  }
  .hero-sub,
  .hero-score-caption,
  .hero-pill,
  .ghost-btn {
    color: #475569 !important;
  }
  .hero-pill {
    background: #f1f5f9 !important;
    border-color: #cbd5e1 !important;
  }
  .el-card {
    box-shadow: none !important;
    border: 1px solid #cbd5e1 !important;
  }
}
</style>
