/**
 * 评估报告 Mock 数据（队员 B）
 * - sess-demo-001：与 docs/00-队友分工与接口契约.md 中 Mock JSON 逐字段一致。
 * - 其余数据用于 GrowthView 成长曲线演示，第 5 天切换真实接口后整体废弃。
 */
import type { InterviewReport, ReportSummary } from '../api/report'

/** 完整报告字典（仅收录有逐题复盘的演示报告） */
const REPORT_MAP: Record<string, InterviewReport> = {
  'sess-demo-001': {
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
      fluencySummary: '语速适中（218字/分钟），但在追问扩容细节时出现3次超过2秒的长停顿。',
      maxPauseMs: 2600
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
            snippet:
              'JDK 1.8 取消 Segment 分段锁，改为对哈希桶头节点加 synchronized，并发度提升至桶数量级别。'
          }
        ]
      },
      {
        question: '高并发场景下 ConcurrentHashMap 扩容时，多个线程如何协作迁移数据？',
        userAnswer: '扩容时会把老数组分成多个迁移区间，每个线程领取一个区间协助迁移...',
        score: 80,
        feedback: '方向正确，但对 sizeCtl 状态位与 ForwardingNode 的作用描述不够完整。',
        ragSources: [
          {
            docName: 'java-backend/01-concurrency-core.md',
            snippet:
              'sizeCtl 在扩容期间记录迁移线程数与区间游标，ForwardingNode 标记已迁移桶，get 请求可无缝转发到新数组。'
          }
        ]
      }
    ]
  },
  'sess-demo-002': {
    sessionId: 'sess-demo-002',
    roleCode: 'java-backend',
    roleName: 'Java 后端开发工程师',
    createdAt: '2026-12-08 20:10:00',
    overallScore: 76,
    dimensions: {
      technicalAccuracy: 80,
      knowledgeDepth: 72,
      logicClarity: 78,
      communication: 76,
      roleFit: 74
    },
    voiceMetrics: {
      totalDurationSec: 240,
      speechRateCharsPerMin: 175,
      longPauseCount: 6,
      fillerWordCount: 11,
      fillerWordsDetail: { 然后: 6, 就是: 3, 嗯: 2 },
      fluencySummary: '语速偏慢（175字/分钟），组织答案时出现6次长停顿，口头禅使用偏多。',
      maxPauseMs: 3400
    },
    strengths: ['对 JVM 垃圾收集器的基础概念掌握扎实。'],
    weaknesses: ['对索引失效场景的枚举不完整，缺少对联合索引最左前缀原则的展开。'],
    suggestions: ['结合本地知识库《MySQL 索引与执行计划》章节补全索引失效清单。'],
    questionReviews: [
      {
        question: '谈谈 JVM 的垃圾收集器演进，G1 相比 CMS 解决了什么问题？',
        userAnswer: 'CMS 是标记清除算法会产生碎片，G1 把堆划分成 region，按回收价值优先回收...',
        score: 82,
        feedback: '对比思路清晰，若补充 G1 的停顿预测模型会更完整。',
        ragSources: [
          {
            docName: 'java-backend/02-jvm-gc.md',
            snippet: 'G1 将堆划分为等大 Region，以可预测停顿时间（pause time goal）驱动回收。'
          }
        ]
      }
    ]
  }
}

/** 历史记录摘要列表（Mock，按时间倒序返回） */
const REPORT_LIST: ReportSummary[] = [
  {
    sessionId: 'sess-demo-001',
    roleCode: 'java-backend',
    roleName: 'Java 后端开发工程师',
    createdAt: '2026-12-15 15:30:00',
    overallScore: 84,
    dimensions: { technicalAccuracy: 86, knowledgeDepth: 80, logicClarity: 85, communication: 82, roleFit: 87 }
  },
  {
    sessionId: 'sess-pa-001',
    roleCode: 'python-algorithm',
    roleName: 'Python 算法工程师',
    createdAt: '2026-12-13 19:05:00',
    overallScore: 71,
    dimensions: { technicalAccuracy: 74, knowledgeDepth: 68, logicClarity: 73, communication: 70, roleFit: 72 }
  },
  {
    sessionId: 'sess-004-java',
    roleCode: 'java-backend',
    roleName: 'Java 后端开发工程师',
    createdAt: '2026-12-12 16:40:00',
    overallScore: 80,
    dimensions: { technicalAccuracy: 82, knowledgeDepth: 78, logicClarity: 80, communication: 79, roleFit: 81 }
  },
  {
    sessionId: 'sess-wf-001',
    roleCode: 'web-frontend',
    roleName: 'Web 前端开发工程师',
    createdAt: '2026-12-10 21:20:00',
    overallScore: 82,
    dimensions: { technicalAccuracy: 84, knowledgeDepth: 79, logicClarity: 82, communication: 83, roleFit: 82 }
  },
  {
    sessionId: 'sess-003-java',
    roleCode: 'java-backend',
    roleName: 'Java 后端开发工程师',
    createdAt: '2026-12-08 20:10:00',
    overallScore: 76,
    dimensions: { technicalAccuracy: 80, knowledgeDepth: 72, logicClarity: 78, communication: 76, roleFit: 74 }
  },
  {
    sessionId: 'sess-002-java',
    roleCode: 'java-backend',
    roleName: 'Java 后端开发工程师',
    createdAt: '2026-12-05 14:00:00',
    overallScore: 72,
    dimensions: { technicalAccuracy: 75, knowledgeDepth: 68, logicClarity: 74, communication: 71, roleFit: 73 }
  },
  {
    sessionId: 'sess-001-java',
    roleCode: 'java-backend',
    roleName: 'Java 后端开发工程师',
    createdAt: '2026-12-01 10:30:00',
    overallScore: 68,
    dimensions: { technicalAccuracy: 70, knowledgeDepth: 64, logicClarity: 69, communication: 67, roleFit: 70 }
  }
]

/** 按 sessionId 取完整报告（支持将 'demo' 映射为默认演示报告），不存在返回 null */
export function mockReport(sessionId: string): InterviewReport | null {
  const key = sessionId === 'demo' ? 'sess-demo-001' : sessionId
  return REPORT_MAP[key] ?? null
}

/** 历史记录摘要列表（时间倒序） */
export function mockReportList(): ReportSummary[] {
  return [...REPORT_LIST].sort((a, b) => b.createdAt.localeCompare(a.createdAt))
}
