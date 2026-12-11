<template>
  <div>
    <!-- 顶部：总分卡片 + 岗位标签 -->
    <el-card shadow="never" style="margin-bottom: 16px;">
      <div style="display: flex; align-items: center; justify-content: space-between; flex-wrap: wrap; gap: 16px;">
        <div style="display: flex; align-items: baseline; gap: 8px;">
          <span style="font-size: 52px; font-weight: 800; line-height: 1;" :style="{ color: scoreColor(mockReport.overallScore) }">
            {{ mockReport.overallScore }}
          </span>
          <span style="color: #909399; font-size: 13px;">综合得分 / 100</span>
        </div>
        <div style="display: flex; align-items: center; gap: 12px; flex-wrap: wrap;">
          <el-tag type="primary" effect="dark" size="large" round>{{ mockReport.roleName }}</el-tag>
          <el-tag type="info" effect="plain">{{ mockReport.roleCode }}</el-tag>
          <span style="color: #909399; font-size: 13px;">
            会话 {{ mockReport.sessionId }} · {{ mockReport.createdAt }}
          </span>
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

      <!-- 右侧：语音表现卡片（语速/停顿/口头禅） -->
      <el-col :xs="24" :md="11">
        <el-card shadow="never" style="height: 100%;">
          <template #header>
            <b>语音表现</b>
            <span style="font-size: 12px; color: #909399; margin-left: 8px;">
              总时长 {{ mockReport.voiceMetrics.totalDurationSec }} 秒 · VoiceFeatureAnalyzer 词级时间戳
            </span>
          </template>
          <el-row :gutter="12">
            <el-col :span="8" v-for="m in voiceStats" :key="m.label" style="margin-bottom: 12px;">
              <div style="background: #f5f7fa; border-radius: 8px; padding: 14px 8px; text-align: center;">
                <div style="font-size: 15px;">{{ m.icon }}</div>
                <div style="font-size: 24px; font-weight: 700; color: #303133; margin-top: 4px;">
                  {{ m.value }}<span style="font-size: 13px; color: #909399; font-weight: 400;">{{ m.unit }}</span>
                </div>
                <div style="font-size: 12px; color: #909399; margin-top: 2px;">{{ m.label }}</div>
              </div>
            </el-col>
          </el-row>
          <div style="margin-bottom: 10px;">
            <span style="font-size: 13px; color: #606266; font-weight: 600;">口头禅明细：</span>
            <el-tag
              v-for="(count, word) in mockReport.voiceMetrics.fillerWordsDetail"
              :key="word"
              type="warning"
              effect="plain"
              style="margin: 0 6px 6px 0;"
            >
              “{{ word }}” × {{ count }}
            </el-tag>
          </div>
          <el-alert type="info" :closable="false" :title="mockReport.voiceMetrics.fluencySummary" />
        </el-card>
      </el-col>
    </el-row>

    <!-- 下方：逐题复盘折叠面板（含命中考点标签和改进建议） -->
    <el-card shadow="never">
      <template #header>
        <b>逐题复盘</b>
        <span style="font-size: 12px; color: #909399; margin-left: 8px;">
          共 {{ mockReport.questionReviews.length }} 题，点击展开查看命中考点与改进建议
        </span>
      </template>
      <el-collapse v-model="activeReviews">
        <el-collapse-item
          v-for="(review, i) in mockReport.questionReviews"
          :key="i"
          :name="String(i)"
        >
          <template #title>
            <div style="display: flex; align-items: center; gap: 10px; flex: 1;">
              <span style="color: #909399; font-size: 13px;">Q{{ i + 1 }}</span>
              <span style="font-weight: 600; color: #303133; overflow: hidden; text-overflow: ellipsis; white-space: nowrap;">
                {{ review.question }}
              </span>
              <el-tag :type="reviewScoreType(review.score)" effect="dark" size="small" style="margin-left: auto; flex-shrink: 0;">
                {{ review.score }} 分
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
        <el-collapse-item v-if="mockReport.suggestions.length" name="suggestions">
          <template #title>
            <div style="display: flex; align-items: center; gap: 10px;">
              <span style="font-weight: 600; color: #303133;">📌 整体提升建议</span>
              <span style="color: #909399; font-size: 12px;">{{ mockReport.suggestions.length }} 条</span>
            </div>
          </template>
          <ul style="margin: 0; padding-left: 18px; color: #606266; font-size: 13px;">
            <li v-for="(g, i) in mockReport.suggestions" :key="i" style="margin-bottom: 8px;">{{ g }}</li>
          </ul>
        </el-collapse-item>
      </el-collapse>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import * as echarts from 'echarts'

/**
 * 契约 Mock 数据：docs/00-队友分工与接口契约.md 中
 * GET /api/reports/{sessionId} 返回示例（sess-demo-001），先写死在页面里，
 * 第 5 天后端接口就绪后替换为 axios 请求。
 */
const mockReport = {
  sessionId: 'sess-demo-001',
  roleCode: 'java-backend',
  roleName: 'Java 后端开发工程师',
  createdAt: '2026-12-15 15:30:00',
  overallScore: 84,
  dimensions: {
    technicalAccuracy: 86,
    knowledgeDepth: 80,
    logicClarity: 85,
    communication: 82,
    roleFit: 87
  },
  voiceMetrics: {
    totalDurationSec: 195,
    speechRateCharsPerMin: 218,
    longPauseCount: 3,
    fillerWordCount: 5,
    fillerWordsDetail: { 然后: 3, 嗯: 2 },
    fluencySummary: '语速适中（218字/分钟），但在追问扩容细节时出现3次超过2秒的长停顿。'
  },
  strengths: [
    '对 JDK 1.8 ConcurrentHashMap 的锁粒度优化理解准确，能清晰对比分段锁差异。',
    '回答结构具有总-分条理。'
  ],
  weaknesses: [
    '在分布式场景追问中缺少对一致性权衡（CAP/最终一致性）的定量分析。'
  ],
  suggestions: [
    '建议复习《本地知识库：Java并发核心考点》第 3 节关于高并发扩容与锁升级的内容。',
    '尝试使用 STAR 法则压缩项目背景介绍，减少“然后”等口头禅。'
  ],
  questionReviews: [
    {
      question: '请说说 ConcurrentHashMap 在 JDK 1.8 中的线程安全实现原理。',
      userAnswer: '它底层是数组加链表加红黑树，用 CAS 和 synchronized 锁住桶的头节点...',
      score: 88,
      feedback: '核心机制准确，若能补充扩容协助机制（transfer）会更完整。',
      ragSources: [
        {
          docName: 'java-backend/01-concurrency-core.md',
          snippet: 'JDK 1.8 取消 Segment 分段锁，改为对哈希桶头节点加 synchronized，并发度提升至桶数量级别。'
        }
      ]
    }
  ]
}

const radarRef = ref<HTMLElement | null>(null)
/** 折叠面板：默认展开第一题 */
const activeReviews = ref<string[]>(['0'])
let chart: echarts.ECharts | null = null

/** 雷达图维度（与契约 dimensions 字段一一对应） */
const dimensionTags: Array<{ key: keyof typeof mockReport.dimensions; label: string }> = [
  { key: 'technicalAccuracy', label: '技术准确性' },
  { key: 'knowledgeDepth', label: '知识深度' },
  { key: 'logicClarity', label: '逻辑清晰度' },
  { key: 'communication', label: '沟通表达' },
  { key: 'roleFit', label: '岗位匹配度' }
]

/** 语音表现三项统计（语速/停顿/口头禅） */
const voiceStats = computed(() => [
  { icon: '💬', label: '语速', value: mockReport.voiceMetrics.speechRateCharsPerMin, unit: '字/分钟' },
  { icon: '⏸️', label: '长停顿（>2s）', value: mockReport.voiceMetrics.longPauseCount, unit: '次' },
  { icon: '🗣️', label: '口头禅', value: mockReport.voiceMetrics.fillerWordCount, unit: '次' }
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
  if (!radarRef.value) return
  chart = echarts.init(radarRef.value)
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
            value: dimensionTags.map((d) => mockReport.dimensions[d.key]),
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

onMounted(() => {
  renderRadar()
  window.addEventListener('resize', onResize)
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', onResize)
  chart?.dispose()
  chart = null
})
</script>
