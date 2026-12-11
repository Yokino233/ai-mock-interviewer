/**
 * 评估报告与成长记录 API（队员 B）
 *
 * Mock 切换说明：
 * - 默认使用本地 Mock 数据（契约 JSON，见 docs/00-队友分工与接口契约.md）。
 * - 第 5 天后端接口就绪时，在 frontend/.env 中设置 VITE_USE_MOCK=false，
 *   或直接删除 mock 开关判断，即可无缝切换到真实后端，无需改任何页面代码。
 */
import axios from 'axios'
import { mockReport, mockReportList } from '../mock/reportMock'

const USE_MOCK = import.meta.env.VITE_USE_MOCK !== 'false'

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

/** 获取单次面试的完整评估报告 */
export async function getReport(sessionId: string): Promise<InterviewReport> {
  if (USE_MOCK) {
    const report = mockReport(sessionId)
    if (!report) throw new Error(`未找到面试记录：${sessionId}`)
    return report
  }
  const { data } = await axios.get<InterviewReport>(`/api/reports/${sessionId}`)
  return data
}

/** 获取历史面试记录摘要列表（按时间倒序） */
export async function listReports(): Promise<ReportSummary[]> {
  if (USE_MOCK) return mockReportList()
  const { data } = await axios.get<ReportSummary[]>('/api/reports')
  return data
}
