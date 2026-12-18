/**
 * 评估报告与成长记录 API
 *
 * 数据策略（真实后端优先 + 严格尊重多用户空状态）：
 * - getReport：demo 直接走示例报告；真实 sessionId 优先读刚生成的 sessionStorage 缓存，
 *   否则请求 GET /api/reports/{sessionId}（25s 超时兼容 qwen-max 深度评估）。
 * - listReports：优先请求 GET /api/reports；后端正常返回空数组 [] 时如实返回（展示新用户空状态），
 *   仅在网络断连/后端未启动时降级本地 Mock。
 */
import axios from 'axios'
import { ref } from 'vue'
import { mockReport, mockReportList } from '../mock/reportMock'

export interface DimensionScores {
  technicalAccuracy: number
  knowledgeDepth: number
  logicClarity: number
  communication: number
  roleFit: number
}

export interface VoiceMetrics {
  totalDurationSec: number
  speechRateCharsPerMin: number
  longPauseCount: number
  fillerWordCount: number
  fillerWordsDetail: Record<string, number>
  fluencySummary: string
  maxPauseMs?: number
}

export interface RagSource {
  docName: string
  snippet: string
}

export interface QuestionReview {
  question: string
  userAnswer: string
  score: number
  feedback: string
  ragSources: RagSource[]
}

export interface InterviewReport {
  sessionId: string
  roleCode: string
  roleName: string
  createdAt: string
  overallScore: number
  dimensions: DimensionScores
  voiceMetrics: VoiceMetrics
  strengths: string[]
  weaknesses: string[]
  suggestions: string[]
  questionReviews: QuestionReview[]
}

export interface ReportSummary {
  sessionId: string
  roleCode: string
  roleName: string
  createdAt: string
  overallScore: number
  dimensions: DimensionScores
}

const REPORT_CACHE_PREFIX = 'ai_interviewer_report_'
const LATEST_REPORT_ID_KEY = 'ai_interviewer_latest_report_id'

export const latestReportIdRef = ref<string>(sessionStorage.getItem(LATEST_REPORT_ID_KEY) || 'demo')

/**
 * 当前成长数据的真实来源：'api' = 后端真实记录；'mock' = 后端不可达时的本地示例数据。
 * 页面必须据此展示「示例数据」标识，避免答辩现场把 Mock 当成真实战绩。
 */
export const reportDataSource = ref<'api' | 'mock'>('api')

/** 成长列表请求：超时放宽到 15s，并对网络抖动/5xx 自动重试一次。 */
const LIST_TIMEOUT_MS = 15000
const LIST_RETRY_TIMES = 1

export function getLatestReportId(): string {
  const id = sessionStorage.getItem(LATEST_REPORT_ID_KEY) || 'demo'
  if (latestReportIdRef.value !== id) {
    latestReportIdRef.value = id
  }
  return id
}

export function resetLatestReportId() {
  latestReportIdRef.value = 'demo'
}

export function cacheGeneratedReport(report: InterviewReport) {
  if (!report?.sessionId) return
  try {
    sessionStorage.setItem(REPORT_CACHE_PREFIX + report.sessionId, JSON.stringify(report))
    if (report.sessionId !== 'demo') {
      sessionStorage.setItem(LATEST_REPORT_ID_KEY, report.sessionId)
      latestReportIdRef.value = report.sessionId
    }
  } catch {
    // ignore storage quota errors
  }
}

function normalizeReport(raw: Partial<InterviewReport>, fallbackSessionId: string): InterviewReport {
  return {
    sessionId: raw.sessionId || fallbackSessionId,
    roleCode: raw.roleCode || 'java-backend',
    roleName: raw.roleName || '技术岗位',
    createdAt: raw.createdAt || '',
    overallScore: Number(raw.overallScore ?? 0),
    dimensions: {
      technicalAccuracy: Number(raw.dimensions?.technicalAccuracy ?? 0),
      knowledgeDepth: Number(raw.dimensions?.knowledgeDepth ?? 0),
      logicClarity: Number(raw.dimensions?.logicClarity ?? 0),
      communication: Number(raw.dimensions?.communication ?? 0),
      roleFit: Number(raw.dimensions?.roleFit ?? 0)
    },
    voiceMetrics: {
      totalDurationSec: Number(raw.voiceMetrics?.totalDurationSec ?? 0),
      speechRateCharsPerMin: Number(raw.voiceMetrics?.speechRateCharsPerMin ?? 0),
      longPauseCount: Number(raw.voiceMetrics?.longPauseCount ?? 0),
      maxPauseMs: raw.voiceMetrics?.maxPauseMs ?? 0,
      fillerWordCount: Number(raw.voiceMetrics?.fillerWordCount ?? 0),
      fillerWordsDetail: raw.voiceMetrics?.fillerWordsDetail || {},
      fluencySummary: raw.voiceMetrics?.fluencySummary || '暂无语音流畅度评语。'
    },
    strengths: Array.isArray(raw.strengths) ? raw.strengths : [],
    weaknesses: Array.isArray(raw.weaknesses) ? raw.weaknesses : [],
    suggestions: Array.isArray(raw.suggestions) ? raw.suggestions : [],
    questionReviews: Array.isArray(raw.questionReviews)
      ? raw.questionReviews.map((q) => ({
          question: q?.question || '',
          userAnswer: q?.userAnswer || '',
          score: Number(q?.score ?? 0),
          feedback: q?.feedback || '',
          ragSources: Array.isArray(q?.ragSources) ? q.ragSources : []
        }))
      : []
  }
}

export async function getReport(sessionId: string): Promise<InterviewReport> {
  if (sessionId === 'demo') {
    const demo = mockReport('demo')
    if (demo) return normalizeReport(demo, 'demo')
  }

  // 刚结束面试跳过来时直接秒开缓存的真实报告
  try {
    const cached = sessionStorage.getItem(REPORT_CACHE_PREFIX + sessionId)
    if (cached) {
      return normalizeReport(JSON.parse(cached), sessionId)
    }
  } catch {
    // ignore malformed cache
  }

  try {
    const { data } = await axios.get<InterviewReport>(`/api/reports/${sessionId}`, { timeout: 25000 })
    const normalized = normalizeReport(data, sessionId)
    cacheGeneratedReport(normalized)
    return normalized
  } catch (err: any) {
    // 只有 Mock 里确实存在该演示 ID 时才回退 Mock，否则抛出真实错误方便排查
    const fallback = mockReport(sessionId)
    if (fallback) {
      return normalizeReport(fallback, sessionId)
    }
    const serverMsg = err?.response?.data?.error
    throw new Error(serverMsg || `加载评估报告失败（${sessionId}），请确认已登录且后端服务运行正常`)
  }
}

export async function listReports(): Promise<ReportSummary[]> {
  let lastError: any = null

  // 最多请求 1 + LIST_RETRY_TIMES 次：首次偶发超时/502 时重试一次，避免误降级到 Mock
  for (let attempt = 0; attempt <= LIST_RETRY_TIMES; attempt++) {
    try {
      const { data } = await axios.get<ReportSummary[]>('/api/reports', { timeout: LIST_TIMEOUT_MS })
      reportDataSource.value = 'api'
      return Array.isArray(data) ? data : []
    } catch (err: any) {
      // 401 交给全局拦截器跳登录页，不伪造假数据
      if (err?.response?.status === 401) {
        throw err
      }
      lastError = err
      // 4xx（除 401）属于真实的业务/权限响应，重试无意义，直接降级
      const status = err?.response?.status
      if (status && status >= 400 && status < 500) {
        break
      }
    }
  }

  // 真实接口彻底不可用时才回退示例数据，并把来源标记为 mock 供页面提示
  console.warn('[report] 成长记录接口不可用，已降级为示例数据：', lastError?.message || lastError)
  reportDataSource.value = 'mock'
  return mockReportList()
}
