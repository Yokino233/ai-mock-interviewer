<template>
  <div class="editorial-home">
    <!-- 杂志卷首 Hero 版面（纯浅色铜版纸 + 思源宋体 Heavy + 细线分栏） -->
    <section class="masthead-hero">
      <div class="masthead-meta">
        <span class="issue-kicker">ISSUE 01 · TECHNICAL INTERVIEW STUDIO</span>
        <span class="issue-tag">Paraformer 实时语音 · CosyVoice 拟真播报 · 本地 RAG 检索</span>
      </div>

      <div class="masthead-grid">
        <div class="masthead-main">
          <h1 class="masthead-title">技术面试的深度思辨，<br />从每一次开口开始。</h1>
          <p class="masthead-lead">
            面向计算机专业学生的沉浸式模拟面试工作台。即时转写语音表达、检索本地核心考点、针对回答盲区多轮追问，并以五维雷达图与成长曲线忠实记录每一次进步。
          </p>
        </div>

        <aside class="masthead-aside">
          <div class="aside-row">
            <span class="aside-num">03</span>
            <div>
              <div class="aside-label">核心技术方向</div>
              <div class="aside-sub">Java 后端 · Web 前端 · Python 算法</div>
            </div>
          </div>
          <div class="aside-row">
            <span class="aside-num">&lt;1s</span>
            <div>
              <div class="aside-label">实时语音转写</div>
              <div class="aside-sub">词级时间戳采集语速、停顿与口头禅</div>
            </div>
          </div>
          <div class="aside-row">
            <span class="aside-num">05</span>
            <div>
              <div class="aside-label">五维加权评估</div>
              <div class="aside-sub">岗位差异化权重 + RAG 考点逐题溯源</div>
            </div>
          </div>
        </aside>
      </div>
    </section>

    <!-- 第一节：选择目标技术岗位 -->
    <section class="editorial-section">
      <div class="section-bar">
        <div class="section-num">PART 01</div>
        <h2 class="section-title">选择你的目标技术岗位</h2>
        <span class="section-note">不同岗位配备专属题库、本地考点文档与差异化评分权重</span>
      </div>

      <el-row :gutter="20">
        <el-col :span="8" v-for="(role, idx) in roles" :key="role.code">
          <article
            class="role-sheet"
            :class="{ active: selectedRole === role.code }"
            @click="selectedRole = role.code"
          >
            <div class="sheet-top">
              <span class="sheet-index">NO. 0{{ idx + 1 }}</span>
              <span v-if="selectedRole === role.code" class="sheet-selected">已选定</span>
              <span v-else class="sheet-code">{{ role.code }}</span>
            </div>
            <h3 class="sheet-name">{{ role.name }}</h3>
            <p class="sheet-desc">{{ role.description }}</p>
            <div class="sheet-tags">
              <span v-for="t in role.tags" :key="t" class="sheet-tag">{{ t }}</span>
            </div>
          </article>
        </el-col>
      </el-row>
    </section>

    <!-- 第二节：定制面试偏好 -->
    <section class="editorial-section">
      <div class="section-bar">
        <div class="section-num">PART 02</div>
        <h2 class="section-title">定制面试偏好与简历深挖</h2>
        <span class="section-note">粘贴项目经历后，AI 面试官将在开场为你生成专属定向深挖题</span>
      </div>

      <div class="config-sheet">
        <el-form label-position="top">
          <el-row :gutter="28">
            <el-col :span="8">
              <el-form-item label="面试难度梯度">
                <el-radio-group v-model="difficulty">
                  <el-radio-button value="EASY">校招基础</el-radio-button>
                  <el-radio-button value="MEDIUM">标准校招</el-radio-button>
                  <el-radio-button value="HARD">大厂进阶</el-radio-button>
                </el-radio-group>
              </el-form-item>
            </el-col>
            <el-col :span="8">
              <el-form-item label="面试官真人音色（CosyVoice v2）">
                <el-select v-model="voice" style="width: 100%;">
                  <el-option label="知性温和女面试官 · 龙小淳" value="longxiaochun" />
                  <el-option label="沉稳专业男面试官 · 龙诚" value="longcheng" />
                  <el-option label="干练资深架构师 · 龙书" value="longshu" />
                  <el-option label="清晰自然女声 · 龙婉" value="longwan" />
                </el-select>
              </el-form-item>
            </el-col>
            <el-col :span="8">
              <el-form-item :label="`主问题数量：${maxQuestions} 题（填简历将额外增加 1 道定向题）`">
                <el-slider v-model="maxQuestions" :min="2" :max="6" :marks="{ 2: '2题', 4: '4题', 6: '6题' }" />
              </el-form-item>
            </el-col>
          </el-row>

          <el-form-item label="简历 / 核心项目经历片段（选填）" style="margin-top: 8px;">
            <el-input
              v-model="resumeText"
              type="textarea"
              :rows="3"
              placeholder="例如：主导设计基于 Spring Boot + Redis + RocketMQ 的高并发秒杀系统，利用 Lua 脚本实现原子扣减库存，压测 QPS 达到 5000..."
            />
          </el-form-item>

          <div class="cta-bar">
            <span class="cta-hint">当前已选：<strong>{{ currentRoleName }}</strong> · 实时语音 / 文字双模随时切换</span>
            <button type="button" class="cta-btn" @click="startInterview">
              <span>进入模拟面试间</span>
              <span class="cta-arrow">→</span>
            </button>
          </div>
        </el-form>
      </div>
    </section>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'

const router = useRouter()

const roles = [
  {
    code: 'java-backend',
    name: 'Java 后端开发工程师',
    description: '聚焦并发编程、JVM、Spring Boot、MySQL 事务与高并发分布式系统架构。',
    tags: ['Java 并发', 'MySQL / Redis', '高并发架构']
  },
  {
    code: 'web-frontend',
    name: 'Web 前端开发工程师',
    description: '聚焦浏览器事件循环、JS/TS、Vue 3 / React 底层原理、工程化与性能优化。',
    tags: ['Event Loop', 'Vue3 / TS', '首屏性能优化']
  },
  {
    code: 'python-algorithm',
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

onMounted(() => {
  try {
    const saved = sessionStorage.getItem('interview_config')
    if (saved) {
      const parsed = JSON.parse(saved)
      if (parsed.roleCode) selectedRole.value = parsed.roleCode
      if (parsed.difficulty) difficulty.value = parsed.difficulty
      if (parsed.voice) voice.value = parsed.voice
      if (parsed.maxQuestions) maxQuestions.value = Number(parsed.maxQuestions)
      if (typeof parsed.resumeText === 'string') resumeText.value = parsed.resumeText
    }
  } catch {
    // ignore invalid storage
  }
})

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
.masthead-hero {
  background: var(--paper-pure);
  border: 1px solid var(--paper-border);
  border-top: 3px solid var(--cobalt);
  border-radius: 6px;
  padding: 28px 34px 32px;
  margin-bottom: 32px;
}
.masthead-meta {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
  padding-bottom: 16px;
  margin-bottom: 22px;
  border-bottom: 1px solid var(--paper-border);
}
.issue-kicker {
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 0.16em;
  color: var(--cobalt);
}
.issue-tag {
  font-size: 12px;
  color: var(--ink-muted);
}
.masthead-grid {
  display: grid;
  grid-template-columns: 1.45fr 1fr;
  gap: 36px;
  align-items: center;
}
.masthead-title {
  font-family: var(--font-serif);
  font-weight: 900;
  font-size: 34px;
  line-height: 1.32;
  color: var(--ink-primary);
  margin: 0 0 16px;
  letter-spacing: -0.01em;
}
.masthead-lead {
  margin: 0;
  font-size: 14.5px;
  line-height: 1.85;
  color: var(--ink-secondary);
}
.masthead-aside {
  border-left: 1px solid var(--paper-border);
  padding-left: 28px;
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.aside-row {
  display: flex;
  align-items: baseline;
  gap: 14px;
}
.aside-num {
  font-family: var(--font-serif);
  font-weight: 900;
  font-size: 24px;
  color: var(--cobalt);
  min-width: 44px;
}
.aside-label {
  font-size: 14px;
  font-weight: 700;
  color: var(--ink-primary);
}
.aside-sub {
  font-size: 12px;
  color: var(--ink-muted);
  margin-top: 2px;
}
.editorial-section {
  margin-bottom: 30px;
}
.section-bar {
  display: flex;
  align-items: baseline;
  flex-wrap: wrap;
  gap: 12px;
  margin-bottom: 16px;
  padding-bottom: 10px;
  border-bottom: 1px solid var(--paper-rule);
}
.section-num {
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 0.14em;
  color: var(--cobalt);
}
.section-title {
  font-family: var(--font-serif);
  font-weight: 900;
  font-size: 20px;
  color: var(--ink-primary);
  margin: 0;
}
.section-note {
  font-size: 13px;
  color: var(--ink-muted);
}
.role-sheet {
  background: var(--paper-pure);
  border: 1px solid var(--paper-border);
  border-radius: 6px;
  padding: 22px 24px;
  cursor: pointer;
  height: 100%;
  transition: all 0.2s ease;
  position: relative;
}
.role-sheet:hover {
  border-color: var(--cobalt);
  transform: translateY(-2px);
  box-shadow: 0 8px 24px rgba(28, 25, 23, 0.06);
}
.role-sheet.active {
  border-color: var(--cobalt);
  border-top: 3px solid var(--cobalt);
  background: #FAFBFD;
  box-shadow: 0 8px 24px rgba(29, 78, 216, 0.08);
}
.sheet-top {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 12px;
}
.sheet-index {
  font-family: var(--font-serif);
  font-weight: 900;
  font-size: 13px;
  color: var(--cobalt);
  letter-spacing: 0.06em;
}
.sheet-code {
  font-size: 11.5px;
  color: var(--ink-muted);
}
.sheet-selected {
  font-size: 11.5px;
  font-weight: 700;
  color: #F8F6F0;
  background: var(--cobalt);
  padding: 2px 9px;
  border-radius: 3px;
}
.sheet-name {
  font-family: var(--font-serif);
  font-weight: 900;
  font-size: 19px;
  color: var(--ink-primary);
  margin: 0 0 10px;
}
.sheet-desc {
  font-size: 13.5px;
  color: var(--ink-secondary);
  line-height: 1.7;
  min-height: 46px;
  margin: 0 0 16px;
}
.sheet-tags {
  display: flex;
  gap: 6px;
  flex-wrap: wrap;
}
.sheet-tag {
  font-size: 12px;
  padding: 3px 9px;
  border-radius: 3px;
  background: var(--paper-subtle);
  color: var(--ink-secondary);
  border: 1px solid var(--paper-border);
}
.config-sheet {
  background: var(--paper-pure);
  border: 1px solid var(--paper-border);
  border-radius: 6px;
  padding: 26px 30px;
}
.cta-bar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
  padding-top: 16px;
  margin-top: 8px;
  border-top: 1px solid var(--paper-border);
}
.cta-hint {
  font-size: 13px;
  color: var(--ink-secondary);
}
.cta-btn {
  border: none;
  cursor: pointer;
  padding: 12px 28px;
  border-radius: 4px;
  font-size: 14.5px;
  font-weight: 600;
  letter-spacing: 0.04em;
  color: #F8F6F0;
  background: var(--cobalt);
  display: inline-flex;
  align-items: center;
  gap: 10px;
  transition: background 0.18s ease;
}
.cta-btn:hover {
  background: var(--cobalt-dark);
}
.cta-arrow {
  font-size: 16px;
}
</style>
