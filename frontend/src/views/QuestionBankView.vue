<template>
  <div class="qbank-wrap">
    <!-- 顶部深蓝科技感 Hero -->
    <section class="hero-banner">
      <div class="hero-glow"></div>
      <div class="hero-grid">
        <div class="hero-left">
          <div class="hero-pill">📚 岗位化题库 · 三大岗位精选校招真题 + 本地考点库</div>
          <h1 class="hero-title">核心考点与高频追问，一页看清</h1>
          <p class="hero-desc">
            按目标岗位与题型筛选高频真题，点击卡片即可展开查看评分参考要点与面试官追问方向；选定岗位后可一键进入模拟面试实战检验。
          </p>
          <div class="hero-metrics">
            <div class="metric-item">
              <span class="metric-val">3 大</span>
              <span class="metric-label">技术岗位</span>
            </div>
            <div class="metric-divider"></div>
            <div class="metric-item">
              <span class="metric-val">{{ totalQuestionCount }} 道</span>
              <span class="metric-label">精选真题</span>
            </div>
            <div class="metric-divider"></div>
            <div class="metric-item">
              <span class="metric-val">4 类</span>
              <span class="metric-label">面试题型</span>
            </div>
          </div>
        </div>
        <div class="hero-right">
          <div class="preview-card">
            <div class="preview-dot-row">
              <span class="dot red"></span><span class="dot yellow"></span><span class="dot green"></span>
              <span class="preview-title">Question Bank</span>
            </div>
            <div class="preview-line ai">📘 技术原理 · 请解释浏览器的事件循环机制</div>
            <div class="preview-line user">✅ 核心要点：单线程调用栈 → 清空微任务 → 渲染 → 下一宏任务</div>
            <div class="preview-rag">🔗 高频追问：async/await 在底层如何与微任务队列交互？</div>
          </div>
        </div>
      </div>
    </section>

    <!-- 岗位切换 -->
    <div class="role-tabs">
      <button
        v-for="r in roles"
        :key="r.code"
        type="button"
        class="role-tab"
        :class="{ active: selectedRole === r.code }"
        @click="selectedRole = r.code"
      >
        <span class="role-tab-icon">{{ r.icon }}</span>
        <span class="role-tab-text">
          <span class="role-tab-name">{{ r.name }}</span>
          <span class="role-tab-code">{{ r.code }}</span>
        </span>
      </button>
      <button type="button" class="interview-btn" @click="startInterview">
        <span>开始【{{ currentRoleName }}】模拟面试</span>
        <span class="interview-arrow">→</span>
      </button>
    </div>

    <!-- 筛选区 -->
    <div class="filter-card">
      <div class="filter-row">
        <span class="filter-label">题型筛选</span>
        <div class="cat-pills">
          <button
            v-for="c in categories"
            :key="c.value"
            type="button"
            class="cat-pill"
            :class="{ active: selectedCategory === c.value }"
            @click="selectedCategory = c.value"
          >
            {{ c.label }}
            <span class="cat-count">{{ categoryCount(c.value) }}</span>
          </button>
        </div>
      </div>
      <div class="search-row">
        <el-input
          v-model="keyword"
          class="search-input"
          size="large"
          clearable
          placeholder="输入关键词搜索题干、参考要点或追问方向，例如：事件循环 / 缓存 / 闭包"
        />
        <span class="result-count">当前命中 <b>{{ filteredQuestions.length }}</b> 道题</span>
      </div>
    </div>

    <!-- 加载态 -->
    <div v-if="loading" class="state-box">
      <el-skeleton :rows="6" animated />
    </div>

    <!-- 错误态 -->
    <div v-else-if="errorMsg" class="state-box">
      <p class="error-text">{{ errorMsg }}</p>
      <el-button type="primary" @click="loadQuestions">重新加载</el-button>
    </div>

    <!-- 空状态 -->
    <div v-else-if="filteredQuestions.length === 0" class="state-box">
      <el-empty description="没有符合条件的题目，换个关键词或筛选条件试试" />
    </div>

    <!-- 题目卡片列表 -->
    <div v-else class="question-list">
      <article
        v-for="(q, idx) in filteredQuestions"
        :key="q.id"
        class="q-card"
        :class="{ expanded: isExpanded(q.id) }"
      >
        <div class="q-head" @click="toggleExpand(q.id)">
          <span class="q-index">{{ String(idx + 1).padStart(2, '0') }}</span>
          <div class="q-main">
            <div class="q-tags">
              <span class="tag cat-tag" :class="'cat-' + q.category.toLowerCase()">{{ categoryLabel(q.category) }}</span>
              <span class="tag diff-tag" :class="'diff-' + q.difficulty.toLowerCase()">{{ difficultyLabel(q.difficulty) }}</span>
              <span class="q-id">{{ q.id }}</span>
            </div>
            <h3 class="q-title">{{ q.title }}</h3>
          </div>
          <span class="q-toggle">{{ isExpanded(q.id) ? '收起 ▲' : '展开 ▼' }}</span>
        </div>

        <div v-if="isExpanded(q.id)" class="q-body">
          <div class="q-section">
            <div class="q-section-title">
              <span class="section-dot">◆</span>核心参考要点
            </div>
            <ol class="kp-list">
              <li v-for="(kp, i) in q.keyPoints" :key="i">{{ kp }}</li>
            </ol>
          </div>
          <div class="q-section">
            <div class="q-section-title">
              <span class="section-dot follow">➤</span>高频追问方向
            </div>
            <ul class="fu-list">
              <li v-for="(fu, i) in q.followUps" :key="i">{{ fu }}</li>
            </ul>
          </div>
        </div>
      </article>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import axios from 'axios'

/** 与后端 QuestionItem record 字段一一对应 */
interface QuestionItem {
  id: string
  roleCode: string
  category: string
  difficulty: string
  title: string
  keyPoints: string[]
  followUps: string[]
}

interface RoleOption {
  code: string
  icon: string
  name: string
}

interface CategoryOption {
  value: string
  label: string
}

const router = useRouter()

const roles: RoleOption[] = [
  { code: 'java-backend', icon: '☕', name: 'Java 后端开发工程师' },
  { code: 'web-frontend', icon: '⚡', name: 'Web 前端开发工程师' },
  { code: 'python-algorithm', icon: '🧠', name: 'Python 算法工程师' }
]

const categories: CategoryOption[] = [
  { value: 'ALL', label: '全部' },
  { value: 'TECHNICAL', label: '技术原理' },
  { value: 'SCENARIO', label: '场景设计' },
  { value: 'PROJECT', label: '项目深挖' },
  { value: 'BEHAVIORAL', label: '行为软素质' }
]

const CATEGORY_LABEL: Record<string, string> = {
  TECHNICAL: '技术原理',
  SCENARIO: '场景设计',
  PROJECT: '项目深挖',
  BEHAVIORAL: '行为软素质'
}

const DIFFICULTY_LABEL: Record<string, string> = {
  EASY: '基础',
  MEDIUM: '标准',
  HARD: '进阶'
}

const selectedRole = ref('java-backend')
const selectedCategory = ref('ALL')
const keyword = ref('')

const questions = ref<QuestionItem[]>([])
const totalQuestionCount = ref(45)
const loading = ref(false)
const errorMsg = ref('')
const expandedIds = ref<string[]>([])

/** 按岗位缓存全量题目，用于题型计数（避免重复请求） */
const roleAllCache = ref<Record<string, QuestionItem[]>>({})

/** 请求序号：快速切换岗位/题型时丢弃过期响应 */
let requestSeq = 0

const currentRoleName = computed(
  () => roles.find((r) => r.code === selectedRole.value)?.name || roles[0].name
)

async function fetchQuestions(roleCode: string, category?: string): Promise<QuestionItem[]> {
  const params: Record<string, string> = { roleCode }
  if (category && category !== 'ALL') params.category = category
  const { data } = await axios.get<QuestionItem[]>('/api/questions', { params })
  return Array.isArray(data) ? data : []
}

async function loadQuestions() {
  const seq = ++requestSeq
  const role = selectedRole.value
  const cat = selectedCategory.value
  loading.value = true
  errorMsg.value = ''

  try {
    if (cat === 'ALL') {
      const all = await fetchQuestions(role)
      if (seq !== requestSeq) return
      roleAllCache.value[role] = all
      questions.value = all
    } else {
      const cachedAll = roleAllCache.value[role]
      const [filtered, all] = await Promise.all([
        fetchQuestions(role, cat),
        cachedAll ? Promise.resolve(cachedAll) : fetchQuestions(role)
      ])
      if (seq !== requestSeq) return
      roleAllCache.value[role] = all
      questions.value = filtered
    }
  } catch {
    if (seq !== requestSeq) return
    questions.value = []
    errorMsg.value = '题库加载失败，请确认后端服务已启动（GET /api/questions）后重试'
  } finally {
    if (seq === requestSeq) loading.value = false
  }
}

onMounted(async () => {
  try {
    const { data } = await axios.get<{ roles?: Record<string, { questions?: number }> }>('/api/knowledge/stats')
    if (data?.roles) {
      const sum = Object.values(data.roles).reduce((acc, item) => acc + Number(item?.questions || 0), 0)
      if (sum > 0) totalQuestionCount.value = sum
    }
  } catch {
    // keep fallback count
  }
})

watch(
  [selectedRole, selectedCategory],
  () => {
    expandedIds.value = []
    loadQuestions()
  },
  { immediate: true }
)

/** 客户端关键词搜索：题干、参考要点、追问方向 */
const filteredQuestions = computed(() => {
  const kw = keyword.value.trim().toLowerCase()
  if (!kw) return questions.value
  return questions.value.filter(
    (q) =>
      q.title.toLowerCase().includes(kw) ||
      q.keyPoints.some((k) => k.toLowerCase().includes(kw)) ||
      q.followUps.some((f) => f.toLowerCase().includes(kw))
  )
})

/** 各题型数量：基于当前岗位全量缓存统计 */
function categoryCount(cat: string): number {
  const all = roleAllCache.value[selectedRole.value]
  if (!all) return cat === 'ALL' ? questions.value.length : 0
  if (cat === 'ALL') return all.length
  return all.filter((q) => q.category === cat).length
}

function categoryLabel(cat: string): string {
  return CATEGORY_LABEL[cat] || cat
}

function difficultyLabel(diff: string): string {
  return DIFFICULTY_LABEL[diff] || diff
}

function isExpanded(id: string): boolean {
  return expandedIds.value.includes(id)
}

function toggleExpand(id: string) {
  const idx = expandedIds.value.indexOf(id)
  if (idx >= 0) {
    expandedIds.value.splice(idx, 1)
  } else {
    expandedIds.value.push(id)
  }
}

/** 一键进入当前岗位模拟面试（保留首页已设置的偏好配置） */
function startInterview() {
  let saved: Record<string, unknown> = {}
  try {
    saved = JSON.parse(sessionStorage.getItem('interview_config') || '{}')
  } catch {
    saved = {}
  }
  sessionStorage.setItem(
    'interview_config',
    JSON.stringify({
      roleCode: selectedRole.value,
      difficulty: saved.difficulty || 'MEDIUM',
      voice: saved.voice || 'longxiaochun',
      maxQuestions: saved.maxQuestions || 3,
      resumeText: saved.resumeText || ''
    })
  )
  router.push({ path: '/interview', query: { role: selectedRole.value } })
}
</script>

<style scoped>
.qbank-wrap {
  padding: 4px 0 40px;
}

/* ===== Hero Banner（日系人文编辑杂志风） ===== */
.hero-banner {
  position: relative;
  overflow: hidden;
  border-radius: 6px;
  padding: 28px 34px;
  margin-bottom: 24px;
  background: var(--paper-pure);
  border: 1px solid var(--paper-border);
  border-top: 3px solid var(--cobalt);
  color: var(--ink-primary);
}
.hero-glow {
  display: none;
}
.hero-grid {
  position: relative;
  display: grid;
  grid-template-columns: 1.35fr 1fr;
  gap: 28px;
  align-items: center;
}
.hero-pill {
  display: inline-block;
  padding: 4px 12px;
  border-radius: 3px;
  font-size: 11.5px;
  font-weight: 700;
  letter-spacing: 0.08em;
  color: var(--cobalt);
  background: var(--cobalt-soft);
  border: 1px solid var(--cobalt-border);
  margin-bottom: 14px;
}
.hero-title {
  font-family: var(--font-serif);
  margin: 0 0 12px;
  font-size: 28px;
  font-weight: 900;
  color: var(--ink-primary);
  letter-spacing: -0.01em;
}
.hero-desc {
  margin: 0 0 22px;
  color: var(--ink-secondary);
  font-size: 14px;
  line-height: 1.8;
}
.hero-metrics {
  display: flex;
  align-items: center;
  gap: 24px;
}
.metric-item {
  display: flex;
  flex-direction: column;
}
.metric-val {
  font-family: var(--font-serif);
  font-size: 24px;
  font-weight: 900;
  color: var(--cobalt);
}
.metric-label {
  font-size: 12px;
  color: var(--ink-muted);
}
.metric-divider {
  width: 1px;
  height: 28px;
  background: var(--paper-border);
}
.preview-card {
  background: var(--paper-card);
  border: 1px solid var(--paper-border);
  border-radius: 6px;
  padding: 16px 18px;
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.preview-dot-row {
  display: flex;
  align-items: center;
  gap: 6px;
  padding-bottom: 8px;
  border-bottom: 1px solid var(--paper-border);
}
.dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
}
.dot.red { background: #E11D48; opacity: 0.7; }
.dot.yellow { background: #D97706; opacity: 0.7; }
.dot.green { background: #16A34A; opacity: 0.7; }
.preview-title {
  margin-left: 6px;
  font-size: 11px;
  letter-spacing: 0.12em;
  color: var(--ink-muted);
}
.preview-line {
  font-size: 12.5px;
  line-height: 1.6;
  padding: 9px 12px;
  border-radius: 4px;
}
.preview-line.ai {
  background: var(--paper-pure);
  border: 1px solid var(--paper-border);
  border-left: 3px solid var(--cobalt);
  color: var(--ink-primary);
}
.preview-line.user {
  background: #F0FDF4;
  border: 1px solid #BBF7D0;
  color: #166534;
}
.preview-rag {
  font-size: 12px;
  color: var(--cobalt);
  padding-left: 4px;
}

/* ===== 岗位切换 ===== */
.role-tabs {
  display: flex;
  align-items: stretch;
  gap: 12px;
  margin-bottom: 18px;
  flex-wrap: wrap;
}
.role-tab {
  display: flex;
  align-items: center;
  gap: 10px;
  flex: 1;
  min-width: 180px;
  padding: 12px 16px;
  border-radius: 6px;
  border: 1px solid var(--paper-border);
  background: var(--paper-pure);
  cursor: pointer;
  text-align: left;
  transition: all 0.18s ease;
}
.role-tab:hover {
  border-color: var(--cobalt);
}
.role-tab.active {
  border-color: var(--cobalt);
  border-top: 3px solid var(--cobalt);
  background: #FAFBFD;
}
.role-tab-icon {
  width: 34px;
  height: 34px;
  border-radius: 4px;
  background: var(--paper-subtle);
  font-size: 17px;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}
.role-tab-text {
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.role-tab-name {
  font-family: var(--font-serif);
  font-size: 14.5px;
  font-weight: 900;
  color: var(--ink-primary);
}
.role-tab-code {
  font-size: 11px;
  color: var(--ink-muted);
}
.interview-btn {
  border: none;
  cursor: pointer;
  padding: 0 22px;
  border-radius: 4px;
  font-size: 14px;
  font-weight: 600;
  color: #F8F6F0;
  background: var(--cobalt);
  display: inline-flex;
  align-items: center;
  gap: 8px;
  transition: background 0.18s ease;
  white-space: nowrap;
}
.interview-btn:hover {
  background: var(--cobalt-dark);
}
.interview-arrow {
  font-size: 16px;
}

/* ===== 筛选区 ===== */
.filter-card {
  background: var(--paper-pure);
  border-radius: 6px;
  padding: 18px 22px;
  border: 1px solid var(--paper-border);
  margin-bottom: 18px;
  display: flex;
  flex-direction: column;
  gap: 14px;
}
.filter-row {
  display: flex;
  align-items: center;
  gap: 14px;
  flex-wrap: wrap;
}
.filter-label {
  font-size: 13px;
  font-weight: 600;
  color: var(--ink-secondary);
  flex-shrink: 0;
}
.cat-pills {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}
.cat-pill {
  border: 1px solid var(--paper-border);
  background: var(--paper-card);
  color: var(--ink-secondary);
  border-radius: 4px;
  padding: 6px 14px;
  font-size: 13px;
  font-weight: 500;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  transition: all 0.18s ease;
}
.cat-pill:hover {
  border-color: var(--cobalt);
  color: var(--cobalt);
}
.cat-pill.active {
  background: var(--cobalt);
  border-color: var(--cobalt);
  color: #F8F6F0;
}
.cat-count {
  font-size: 11px;
  padding: 1px 6px;
  border-radius: 3px;
  background: rgba(28, 25, 23, 0.08);
  color: var(--ink-secondary);
}
.cat-pill.active .cat-count {
  background: rgba(255, 255, 255, 0.22);
  color: #F8F6F0;
}
.search-row {
  display: flex;
  align-items: center;
  gap: 16px;
}
.search-input {
  max-width: 620px;
}
.result-count {
  font-size: 13px;
  color: #64748b;
  white-space: nowrap;
}
.result-count b {
  color: #2563eb;
  font-size: 15px;
}

/* ===== 状态区 ===== */
.state-box {
  background: #ffffff;
  border-radius: 16px;
  border: 1px solid #e2e8f0;
  padding: 28px;
  box-shadow: 0 4px 14px rgba(15, 23, 42, 0.04);
}
.error-text {
  margin: 0 0 14px;
  color: #b91c1c;
  font-size: 14px;
}

/* ===== 题目卡片 ===== */
.question-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.q-card {
  background: #ffffff;
  border-radius: 16px;
  border: 1px solid #e2e8f0;
  box-shadow: 0 4px 14px rgba(15, 23, 42, 0.04);
  transition: border-color 0.2s ease, box-shadow 0.2s ease;
  overflow: hidden;
}
.q-card:hover {
  border-color: #bfdbfe;
  box-shadow: 0 10px 24px rgba(15, 23, 42, 0.08);
}
.q-card.expanded {
  border-color: #93c5fd;
}
.q-head {
  display: flex;
  align-items: flex-start;
  gap: 16px;
  padding: 18px 22px;
  cursor: pointer;
}
.q-index {
  font-size: 22px;
  font-weight: 800;
  color: #cbd5e1;
  line-height: 1.1;
  min-width: 34px;
  flex-shrink: 0;
}
.q-card.expanded .q-index {
  color: #2563eb;
}
.q-main {
  flex: 1;
  min-width: 0;
}
.q-tags {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  margin-bottom: 8px;
}
.tag {
  font-size: 11.5px;
  font-weight: 600;
  padding: 2px 9px;
  border-radius: 6px;
  line-height: 1.6;
}
.cat-tag.cat-technical { background: #eff6ff; color: #1d4ed8; }
.cat-tag.cat-scenario { background: #f0fdfa; color: #0f766e; }
.cat-tag.cat-project { background: #f5f3ff; color: #6d28d9; }
.cat-tag.cat-behavioral { background: #fffbeb; color: #b45309; }
.diff-tag.diff-easy { background: #ecfdf5; color: #047857; }
.diff-tag.diff-medium { background: #eff6ff; color: #1d4ed8; }
.diff-tag.diff-hard { background: #fef2f2; color: #b91c1c; }
.q-id {
  font-size: 11.5px;
  color: #94a3b8;
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
}
.q-title {
  margin: 0;
  font-size: 15px;
  font-weight: 600;
  color: #0f172a;
  line-height: 1.6;
}
.q-toggle {
  font-size: 12.5px;
  font-weight: 600;
  color: #2563eb;
  white-space: nowrap;
  flex-shrink: 0;
  padding-top: 4px;
}
.q-body {
  border-top: 1px dashed #e2e8f0;
  padding: 18px 22px 22px 72px;
  display: flex;
  flex-direction: column;
  gap: 16px;
  background: linear-gradient(180deg, #f8fafc 0%, #ffffff 100%);
}
.q-section-title {
  font-size: 13px;
  font-weight: 700;
  color: #0f172a;
  margin-bottom: 8px;
  display: flex;
  align-items: center;
  gap: 6px;
}
.section-dot {
  color: #2563eb;
  font-size: 11px;
}
.section-dot.follow {
  color: #0d9488;
}
.kp-list,
.fu-list {
  margin: 0;
  padding-left: 20px;
  display: flex;
  flex-direction: column;
  gap: 6px;
  color: #334155;
  font-size: 13.5px;
  line-height: 1.75;
}
.kp-list li,
.fu-list li {
  padding-left: 2px;
}
@media (max-width: 900px) {
  .hero-grid {
    grid-template-columns: 1fr;
  }
  .q-body {
    padding-left: 22px;
  }
  .search-row {
    flex-direction: column;
    align-items: flex-start;
  }
  .search-input {
    width: 100%;
  }
}
</style>
