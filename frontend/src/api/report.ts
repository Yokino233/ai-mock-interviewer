/**
 * 评估报告与成长记录 API（队员 B）
 *
 * 数据策略（真实后端优先 + 自动降级，无需手动改环境变量）：
 * - getReport：优先请求 GET /api/reports/{sessionId}；
 *   sessionId === 'demo' 或请求异常时自动回退本地 Mock 数据。
 * - listReports：优先请求 GET /api/reports（兼容 /api/growth）；
 *   请求异常时自动回退本地 Mock 列表。
 * 后端（ReportController）与 Mock 契约均见 docs/00-队友分工与接口契约.md。
 */
import axios from 'axios'
import { mockReport, mockReportList } from '../mock/reportMock'

/** 岗位维度得分（接口契约 GET /api/reports/{sessionId} 的 dimensions 字段） */
export interface DimensionScores {
  technicalAccuracy: number
  knowledgeDepth: number
  logicClarity: number
  communication: number
  roleFit: number
}

/** 语音特征指标（队员 C 的 VoiceFeatureAnalyzer 产出） */
export interface VoiceMetrics {
  totalDurationSec: number
  speechRateCharsPerMin: number
  longPauseCount: number
  fillerWordCount: number
  fillerWordsDetail: Record<string, number>
  fluencySummary: string
  /** 最长单次停顿（毫秒），队员 C 新增字段；后端旧数据可能缺失 */
  maxPauseMs?: number
}

/** RAG 命中的本地考点来源 */
export interface RagSource {
  docName: string
  snippet: string
}

/** 逐题复盘记录 */
export interface QuestionReview {
  question: string
  userAnswer: string
  score: number
  feedback: string
  ragSources: RagSource[]
}

/** 单次面试的完整评估报告（契约 JSON） */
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

/**
 * 历史面试记录摘要（GET /api/reports 列表接口）。
 * 契约文档未给出此接口，Mock 阶段由队员 B 定义：返回各次面试的
 * sessionId、岗位、时间、总分与维度分，供成长曲线折线图使用。
 */
export interface ReportSummary {
  sessionId: string
  roleCode: string
  roleName: string
  createdAt: string
  overallScore: number
  dimensions: DimensionScores
}

/** 获取单次面试的完整评估报告：真实接口优先，demo 或异常时回退 Mock */
export async function getReport(sessionId: string): Promise<InterviewReport> {
  if (sessionId === 'demo') {
    return requireMock(sessionId)
  }
  try {
    const { data } = await axios.get<InterviewReport>(`/api/reports/${sessionId}`)
    return data
  } catch {
    // 后端未启动/接口异常时静默降级到本地 Mock
    return requireMock(sessionId)
  }
}

/** 从 Mock 中取报告，取不到抛出明确错误（由页面展示错误态） */
function requireMock(sessionId: string): InterviewReport {
  // 顶栏导航与无参数路由用的是 'demo'，Mock 数据的键是 'sess-demo-001'
  const report = mockReport(sessionId) ?? (sessionId === 'demo' ? mockReport('sess-demo-001') : null)
  if (!report) throw new Error(`未找到面试记录：${sessionId}`)
  return report
}

/** 获取历史面试记录摘要列表（时间倒序）：真实接口优先，异常时回退 Mock */
export async function listReports(): Promise<ReportSummary[]> {
  try {
    const { data } = await axios.get<ReportSummary[]>('/api/reports')
    // 空数组是合法结果（新注册账号还没有历史），不能降级成 Mock，
    // 否则新用户会看到不属于自己的“历史记录”和成长曲线。
    if (Array.isArray(data)) return data
    return mockReportList()
  } catch {
    // 后端未启动/接口异常时静默降级到本地 Mock
    return mockReportList()
  }
}
