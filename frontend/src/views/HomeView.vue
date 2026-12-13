<template>
  <div class="home-wrap">
    <!-- 顶部科技感 Hero Banner -->
    <section class="hero-banner">
      <div class="hero-glow"></div>
      <div class="hero-grid">
        <div class="hero-left">
          <div class="hero-pill">✨ 多模态 AI 面试官 · Paraformer 实时语音 + CosyVoice 拟真播报 + 本地 RAG</div>
          <h1 class="hero-title">沉浸式技术岗模拟面试与能力跃迁</h1>
          <p class="hero-desc">
            告别死板刷题。开口即识别、实时检索岗位核心考点、针对你的回答薄弱点动态深挖追问，并生成可量化的五维能力雷达图与成长曲线。
          </p>
          <div class="hero-metrics">
            <div class="metric-item">
              <span class="metric-val">3 大</span>
              <span class="metric-label">核心技术岗位</span>
            </div>
            <div class="metric-divider"></div>
            <div class="metric-item">
              <span class="metric-val">&lt; 1s</span>
              <span class="metric-label">实时语音字幕</span>
            </div>
            <div class="metric-divider"></div>
            <div class="metric-item">
              <span class="metric-val">5 维</span>
              <span class="metric-label">加权量化评估</span>
            </div>
          </div>
        </div>
        <div class="hero-right">
          <div class="preview-card">
            <div class="preview-dot-row">
              <span class="dot red"></span><span class="dot yellow"></span><span class="dot green"></span>
              <span class="preview-title">Live Interview Engine</span>
            </div>
            <div class="preview-line ai">🎙️ 面试官：能结合 putVal() 说说 JDK 1.8 的锁粒度优化吗？</div>
            <div class="preview-line user">💬 实时字幕：它放弃了 Segment 分段锁，改用 CAS + synchronized...</div>
            <div class="preview-rag">📚 命中本地知识库：java-backend/01-concurrency-core.md</div>
          </div>
        </div>
      </div>
    </section>

    <!-- 岗位选择区 -->
    <div class="section-head">
      <h2>第一步：选择你的目标技术岗位</h2>
      <span>不同岗位配备差异化题库、本地 RAG 知识库与五维评估权重</span>
    </div>

    <el-row :gutter="20" style="margin-bottom: 24px;">
      <el-col :span="8" v-for="role in roles" :key="role.code">
        <div
          class="role-card"
          :class="[role.theme, { active: selectedRole === role.code }]"
          @click="selectedRole = role.code"
        >
          <div class="role-top">
            <div class="role-icon">{{ role.icon }}</div>
            <span v-if="selectedRole === role.code" class="selected-badge">当前已选 ✓</span>
          </div>
          <h3 class="role-name">{{ role.name }}</h3>
          <p class="role-desc">{{ role.description }}</p>
          <div class="role-tags">
            <span v-for="t in role.tags" :key="t" class="role-tag">{{ t }}</span>
          </div>
        </div>
      </el-col>
    </el-row>

    <!-- 面试偏好与简历配置卡片 -->
    <div class="config-card">
      <div class="config-head">
        <h3>第二步：自定义面试配置（可选）</h3>
        <span>粘贴简历项目经历后，AI 面试官将在开场为你生成专属项目深挖题</span>
      </div>

      <el-form label-position="top">
        <el-row :gutter="24">
          <el-col :span="8">
            <el-form-item label="面试难度">
              <el-radio-group v-model="difficulty" class="full-radio">
                <el-radio-button value="EASY">校招基础</el-radio-button>
                <el-radio-button value="MEDIUM">标准校招</el-radio-button>
                <el-radio-button value="HARD">大厂进阶</el-radio-button>
              </el-radio-group>
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="面试官真人音色（CosyVoice）">
              <el-select v-model="voice" style="width: 100%;">
                <el-option label="知性温和女面试官（龙小淳）" value="longxiaochun" />
                <el-option label="沉稳专业男面试官（龙诚）" value="longcheng" />
                <el-option label="干练资深架构师（龙书）" value="longshu" />
                <el-option label="清晰自然女声（龙婉）" value="longwan" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item :label="`主问题数量：${maxQuestions} 题（含动态追问）`">
              <el-slider v-model="maxQuestions" :min="2" :max="6" :marks="{ 2: '2题', 4: '4题', 6: '6题' }" />
            </el-form-item>
          </el-col>
        </el-row>

        <el-form-item label="简历 / 核心项目经历片段（选填）">
          <el-input
            v-model="resumeText"
            type="textarea"
            :rows="3"
            placeholder="例如：主导设计基于 Spring Boot + Redis + RocketMQ 的高并发秒杀系统，利用 Lua 脚本实现原子扣减库存，压测 QPS 达到 5000..."
          />
        </el-form-item>

        <div class="cta-row">
          <button type="button" class="cta-btn" @click="startInterview">
            <span>立即进入【{{ currentRoleName }}】模拟面试间</span>
            <span class="cta-arrow">→</span>
          </button>
        </div>
      </el-form>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'

const router = useRouter()

const roles = [
  {
    code: 'java-backend',
    icon: '☕',
    theme: 'theme-blue',
    name: 'Java 后端开发工程师',
    description: '聚焦并发编程、JVM、Spring Boot、MySQL 事务与高并发分布式系统架构。',
    tags: ['Java 并发', 'MySQL / Redis', '高并发架构']
  },
  {
    code: 'web-frontend',
    icon: '⚡',
    theme: 'theme-teal',
    name: 'Web 前端开发工程师',
    description: '聚焦浏览器事件循环、JS/TS、Vue 3 / React 底层原理、工程化与性能优化。',
    tags: ['Event Loop', 'Vue3 / TS', '首屏性能优化']
  },
  {
    code: 'python-algorithm',
    icon: '🧠',
    theme: 'theme-purple',
    name: 'Python 算法工程师',
    description: '聚焦数据结构、机器学习与深度学习核心原理、Transformer 与工程部署。',
    tags: ['Transformer', 'ML / DL 原理', '模型推理优化']
  }
]

const selectedRole = ref('java-backend')
const difficulty = ref('MEDIUM')
const voice = ref('longxiaochun')
const maxQuestions = ref(3)
const resumeText = ref('')

const currentRoleName = computed(
  () => roles.find((r) => r.code === selectedRole.value)?.name || 'Java 后端开发工程师'
)

function startInterview() {
  sessionStorage.setItem(
    'interview_config',
    JSON.stringify({
      roleCode: selectedRole.value,
      difficulty: difficulty.value,
      voice: voice.value,
      maxQuestions: maxQuestions.value,
      resumeText: resumeText.value.trim()
    })
  )
  router.push({ path: '/interview', query: { role: selectedRole.value } })
}
</script>

<style scoped>
.hero-banner {
  position: relative;
  overflow: hidden;
  border-radius: 20px;
  padding: 32px 36px;
  margin-bottom: 28px;
  background: linear-gradient(135deg, #0f172a 0%, #1e293b 52%, #1e1b4b 100%);
  color: #f8fafc;
  box-shadow: 0 20px 40px rgba(15, 23, 42, 0.16);
}
.hero-glow {
  position: absolute;
  top: -80px;
  right: -60px;
  width: 340px;
  height: 340px;
  border-radius: 50%;
  background: radial-gradient(circle, rgba(99, 102, 241, 0.45) 0%, rgba(37, 99, 235, 0) 70%);
  pointer-events: none;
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
  padding: 6px 14px;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 500;
  color: #c7d2fe;
  background: rgba(99, 102, 241, 0.22);
  border: 1px solid rgba(165, 180, 252, 0.3);
  margin-bottom: 14px;
}
.hero-title {
  margin: 0 0 12px;
  font-size: 28px;
  font-weight: 800;
  letter-spacing: -0.3px;
}
.hero-desc {
  margin: 0 0 22px;
  color: #cbd5e1;
  font-size: 14px;
  line-height: 1.7;
}
.hero-metrics {
  display: flex;
  align-items: center;
  gap: 20px;
}
.metric-item {
  display: flex;
  flex-direction: column;
}
.metric-val {
  font-size: 20px;
  font-weight: 800;
  color: #60a5fa;
}
.metric-label {
  font-size: 12px;
  color: #94a3b8;
}
.metric-divider {
  width: 1px;
  height: 28px;
  background: rgba(148, 163, 184, 0.25);
}
.preview-card {
  background: rgba(15, 23, 42, 0.72);
  border: 1px solid rgba(148, 163, 184, 0.22);
  border-radius: 14px;
  padding: 16px;
  backdrop-filter: blur(10px);
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.preview-dot-row {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-bottom: 4px;
}
.dot {
  width: 9px;
  height: 9px;
  border-radius: 50%;
}
.dot.red { background: #f87171; }
.dot.yellow { background: #fbbf24; }
.dot.green { background: #34d399; }
.preview-title {
  margin-left: 6px;
  font-size: 11px;
  color: #94a3b8;
}
.preview-line {
  font-size: 12.5px;
  line-height: 1.5;
  padding: 9px 12px;
  border-radius: 9px;
}
.preview-line.ai {
  background: rgba(59, 130, 246, 0.16);
  border: 1px solid rgba(96, 165, 250, 0.25);
  color: #e2e8f0;
}
.preview-line.user {
  background: rgba(16, 185, 129, 0.14);
  border: 1px solid rgba(52, 211, 153, 0.25);
  color: #d1fae5;
}
.preview-rag {
  font-size: 11.5px;
  color: #a5b4fc;
  padding-left: 4px;
}
.section-head {
  display: flex;
  align-items: baseline;
  gap: 12px;
  margin-bottom: 14px;
}
.section-head h2 {
  margin: 0;
  font-size: 18px;
  font-weight: 700;
  color: #0f172a;
}
.section-head span {
  font-size: 13px;
  color: #64748b;
}
.role-card {
  background: #ffffff;
  border-radius: 16px;
  padding: 20px 22px;
  cursor: pointer;
  border: 2px solid #e2e8f0;
  box-shadow: 0 4px 14px rgba(15, 23, 42, 0.04);
  transition: all 0.22s ease;
  height: 100%;
}
.role-card:hover {
  transform: translateY(-4px);
  box-shadow: 0 14px 28px rgba(15, 23, 42, 0.09);
}
.role-card.theme-blue.active {
  border-color: #2563eb;
  background: linear-gradient(180deg, #eff6ff 0%, #ffffff 55%);
}
.role-card.theme-teal.active {
  border-color: #0d9488;
  background: linear-gradient(180deg, #f0fdfa 0%, #ffffff 55%);
}
.role-card.theme-purple.active {
  border-color: #7c3aed;
  background: linear-gradient(180deg, #f5f3ff 0%, #ffffff 55%);
}
.role-top {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 12px;
}
.role-icon {
  width: 44px;
  height: 44px;
  border-radius: 12px;
  background: #f1f5f9;
  font-size: 22px;
  display: flex;
  align-items: center;
  justify-content: center;
}
.selected-badge {
  font-size: 12px;
  font-weight: 600;
  color: #2563eb;
  background: rgba(37, 99, 235, 0.1);
  padding: 4px 10px;
  border-radius: 999px;
}
.role-name {
  margin: 0 0 8px;
  font-size: 17px;
  font-weight: 700;
  color: #0f172a;
}
.role-desc {
  margin: 0 0 14px;
  font-size: 13px;
  color: #475569;
  line-height: 1.6;
  min-height: 42px;
}
.role-tags {
  display: flex;
  gap: 6px;
  flex-wrap: wrap;
}
.role-tag {
  font-size: 11.5px;
  padding: 3px 9px;
  border-radius: 6px;
  background: #f1f5f9;
  color: #334155;
  font-weight: 500;
}
.config-card {
  background: #ffffff;
  border-radius: 18px;
  padding: 24px 28px;
  border: 1px solid #e2e8f0;
  box-shadow: 0 8px 24px rgba(15, 23, 42, 0.05);
}
.config-head {
  display: flex;
  align-items: baseline;
  gap: 12px;
  margin-bottom: 18px;
}
.config-head h3 {
  margin: 0;
  font-size: 17px;
  font-weight: 700;
}
.config-head span {
  font-size: 13px;
  color: #64748b;
}
.cta-row {
  display: flex;
  justify-content: flex-end;
  margin-top: 8px;
}
.cta-btn {
  border: none;
  cursor: pointer;
  padding: 13px 28px;
  border-radius: 12px;
  font-size: 15px;
  font-weight: 700;
  color: #ffffff;
  background: linear-gradient(135deg, #2563eb 0%, #6366f1 100%);
  box-shadow: 0 10px 24px rgba(37, 99, 235, 0.3);
  display: inline-flex;
  align-items: center;
  gap: 10px;
  transition: all 0.2s ease;
}
.cta-btn:hover {
  transform: translateY(-2px);
  box-shadow: 0 14px 28px rgba(37, 99, 235, 0.38);
}
.cta-arrow {
  font-size: 18px;
}
</style>
