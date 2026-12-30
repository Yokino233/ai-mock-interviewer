<template>
  <div class="studio-wrap">
    <!-- 顶部编辑杂志风状态栏（全浅色铜版纸 + 群青点缀） -->
    <div class="studio-header">
      <div class="header-left">
        <span class="live-badge" :class="{ finished: completed }">
          <span class="live-dot"></span>
          {{ completed ? '本场已结束' : '面试进行中' }}
        </span>
        <h2 class="studio-title">{{ roleName }}</h2>
        <span class="progress-pill">第 {{ currentQuestionIndex }} / {{ maxQuestions }} 题</span>
        <span v-if="currentQuestionType === 'FOLLOW_UP'" class="mode-pill warn">动态深挖追问</span>
        <span v-else-if="currentQuestionType === 'RESUME'" class="mode-pill danger">简历定向深挖</span>
      </div>

      <div class="header-right">
        <el-select v-model="selectedVoice" size="small" style="width: 146px;" title="切换面试官真人音色">
          <el-option label="女声 · 龙小淳" value="longxiaochun" />
          <el-option label="男声 · 龙诚" value="longcheng" />
          <el-option label="架构师 · 龙书" value="longshu" />
          <el-option label="女声 · 龙婉" value="longwan" />
        </el-select>
        <el-switch v-model="ttsEnabled" active-text="真人播报" inline-prompt />
        <el-button v-if="sessionId && !completed" type="danger" plain size="small" :loading="finishing" :disabled="submitting || fillingDemo" @click="finishInterview">
          结束并生成报告
        </el-button>
        <el-button v-if="completed && sessionId" type="primary" size="small" @click="goToReport">
          查看评估报告
        </el-button>
        <el-button size="small" :disabled="starting || submitting || finishing || fillingDemo" @click="restartSession">重开一场</el-button>
      </div>
    </div>

    <el-row :gutter="20" style="margin-top: 18px;">
      <!-- 左侧：面试官状态 + 访谈实录对话流 -->
      <el-col :span="15">
        <div class="chat-panel">
          <div class="interviewer-banner">
            <div class="avatar-wrap" :class="{ speaking: isAiSpeaking }">
              <div class="avatar-ring"></div>
              <div class="avatar-core">官</div>
            </div>
            <div class="interviewer-info">
              <div class="interviewer-name">
                <span>AI 技术面试官</span>
                <span class="voice-chip">CosyVoice v2 拟真语音</span>
              </div>
              <div class="interviewer-state">
                <template v-if="starting || submitting">正在结合本地 RAG 知识库思索下一轮提问...</template>
                <template v-else-if="isTtsLoading">正在合成真人语音，请稍候...</template>
                <template v-else-if="isAiSpeaking">正在语音提问中，点击右侧按钮可随时打断并作答</template>
                <template v-else-if="isRecording">正在认真聆听你的回答...</template>
                <template v-else>等待作答，可随时开口或文字回复</template>
              </div>
            </div>
            <div class="wave-bars" :class="{ active: isAiSpeaking }">
              <span></span><span></span><span></span><span></span><span></span>
            </div>
          </div>

          <div ref="chatContainerRef" class="chat-list" v-loading="starting">
            <div v-for="(msg, idx) in messages" :key="idx" class="chat-item" :class="msg.sender">
              <div class="chat-meta">
                <span class="sender-name">{{ msg.sender === 'ai' ? 'AI 面试官' : '我（候选人）' }}</span>
                <span v-if="msg.badge" class="msg-badge" :class="msg.badgeType || 'info'">{{ msg.badge }}</span>
                <button
                  v-if="msg.sender === 'ai'"
                  type="button"
                  class="replay-btn"
                  :disabled="isTtsLoading"
                  @click="speakText(msg.content)"
                  title="重听此条语音"
                >
                  {{ isTtsLoading && activeReplayText === msg.content ? '合成中...' : '重播语音' }}
                </button>
              </div>
              <div class="chat-bubble">{{ msg.content }}</div>

              <div v-if="msg.ragSources && msg.ragSources.length > 0" class="rag-chips">
                <span class="rag-label">命中考点：</span>
                <el-tooltip
                  v-for="(src, sIdx) in msg.ragSources"
                  :key="sIdx"
                  :content="src.snippet"
                  placement="top"
                  :show-after="200"
                >
                  <span class="rag-pill">{{ src.docName }}</span>
                </el-tooltip>
              </div>
            </div>

            <div v-if="submitting" class="chat-item ai">
              <div class="chat-meta">
                <span class="sender-name">AI 面试官</span>
                <span class="msg-badge info">思考中</span>
              </div>
              <div class="chat-bubble thinking-bubble">
                <span>正在结合本地 RAG 考点分析你的回答</span>
                <span class="typing-dots"><i></i><i></i><i></i></span>
              </div>
            </div>
          </div>
        </div>
      </el-col>

      <!-- 右侧：多模态语音与文本控制台 -->
      <el-col :span="9">
        <div class="console-panel">
          <div class="console-head">
            <span class="console-title">多模态作答区</span>
            <el-radio-group v-model="inputMode" size="small">
              <el-radio-button value="VOICE">实时语音</el-radio-button>
              <el-radio-button value="TEXT">文字模式</el-radio-button>
            </el-radio-group>
          </div>

          <div v-if="inputMode === 'VOICE'" class="voice-stage">
            <button
              type="button"
              class="mic-hero-btn"
              :class="{ recording: isRecording }"
              :disabled="completed || submitting || starting || finishing || fillingDemo"
              @click="toggleRecording"
            >
              <span class="mic-text">
                {{ isRecording ? `正在录音 ${recordSeconds}s · 点击结束` : '点击开始语音作答' }}
              </span>
              <span class="mic-sub">阿里云 Paraformer 实时语音识别</span>
            </button>

            <div class="mic-visualizer">
              <div
                v-for="n in 16"
                :key="n"
                class="viz-bar"
                :style="{
                  height: isRecording
                    ? `${Math.max(14, Math.min(100, volumeLevel * (0.45 + ((n * 19) % 10) / 11)))}%`
                    : '14%',
                  opacity: isRecording ? 0.9 : 0.22
                }"
              ></div>
            </div>

            <div class="voice-status-line">
              <span>{{ asrStatus }}</span>
              <span v-if="isRecording" class="rec-pill">● REC</span>
            </div>

            <div v-if="partialText" class="partial-banner">
              <span class="partial-label">实时字幕：</span>{{ partialText }}
            </div>

            <el-alert
              v-if="asrError"
              :title="asrError"
              type="warning"
              show-icon
              :closable="false"
              style="margin-top: 8px;"
            />
          </div>

          <div class="editor-section">
            <div class="editor-head">
              <span>本轮回答内容（语音识别自动写入）</span>
              <div style="display: flex; align-items: center; gap: 6px;">
                <el-button
                  link
                  type="primary"
                  size="small"
                  :loading="fillingDemo"
                  :disabled="completed || isRecording || submitting || finishing || !sessionId"
                  @click="fillDemoAnswer"
                  title="演示辅助：自动填入本题高分参考回答"
                >
                  填入参考答
                </el-button>
                <el-button link type="info" size="small" @click="clearAnswer" :disabled="isRecording || submitting || fillingDemo || finishing">清空</el-button>
              </div>
            </div>
            <el-input
              v-model="answerText"
              type="textarea"
              :rows="7"
              :disabled="completed || submitting || finishing || fillingDemo"
              placeholder="点击上方按钮开口作答，或在此输入回答内容（支持 Ctrl + Enter 快捷提交）..."
              @keydown.ctrl.enter.prevent="submitAnswer"
            />
          </div>

          <div class="console-footer">
            <div class="stat-text">
              字数 <strong>{{ answerText.trim().length }}</strong>
              <template v-if="collectedWordTokens.length > 0">
                · 词级时间戳 <strong>{{ collectedWordTokens.length }}</strong> 词
              </template>
            </div>
            <button
              type="button"
              class="submit-btn"
              :disabled="completed || submitting || finishing || fillingDemo || (!answerText.trim() && !partialText.trim())"
              @click="submitAnswer"
            >
              {{ submitting ? '面试官思考中...' : isRecording ? '停止并提交回答 →' : '提交本轮回答 →' }}
            </button>
          </div>
        </div>
      </el-col>
    </el-row>
  </div>
</template>

<script setup lang="ts">
import { nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { onBeforeRouteLeave, useRoute, useRouter } from 'vue-router'
import axios from 'axios'
import { ElLoading, ElMessage, ElMessageBox } from 'element-plus'
import { RealtimeAsrClient, type WordToken } from '../utils/audioRecorder'
import { cacheGeneratedReport } from '../api/report'
import { getSavedServerUrl } from '../utils/serverConfig'

interface RagSource {
  docName: string
  snippet: string
  score: number
}

interface ChatMessage {
  sender: 'ai' | 'user'
  content: string
  badge?: string
  badgeType?: 'primary' | 'success' | 'warning' | 'danger' | 'info'
  ragSources?: RagSource[]
}

const route = useRoute()
const router = useRouter()

const sessionId = ref('')
const roleCode = ref(String(route.query.role || 'java-backend'))
const roleName = ref('AI 模拟面试')
// A follow-up advances turnIndex while the displayed question number stays the same.
const turnIndex = ref(1)
const currentQuestionIndex = ref(1)
const maxQuestions = ref(3)
const currentQuestionType = ref('MAIN')
const completed = ref(false)

const starting = ref(false)
const submitting = ref(false)
const finishing = ref(false)
const fillingDemo = ref(false)
const ttsEnabled = ref(true)
const selectedVoice = ref('longxiaochun')
const isAiSpeaking = ref(false)
const isTtsLoading = ref(false)
const activeReplayText = ref('')

const messages = ref<ChatMessage[]>([])
const chatContainerRef = ref<HTMLElement | null>(null)

const inputMode = ref<'VOICE' | 'TEXT'>('VOICE')
const isRecording = ref(false)
const recordSeconds = ref(0)
const volumeLevel = ref(0)
const asrStatus = ref('点击按钮开口作答，或随时切换文字模式')
const asrError = ref('')
const partialText = ref('')
const answerText = ref('')
const audioDurationMs = ref(0)
const collectedWordTokens = ref<WordToken[]>([])

const asrClient = new RealtimeAsrClient()
let timerHandle: number | null = null
let currentAudio: HTMLAudioElement | null = null
let ttsAbortController: AbortController | null = null
let ttsRequestSeq = 0
const frontendAudioCache = new Map<string, string>()

watch(ttsEnabled, (enabled) => {
  if (!enabled) {
    stopSpeech()
  }
})

watch(selectedVoice, () => {
  stopSpeech()
})

onMounted(() => {
  startSession()
})

onBeforeRouteLeave(async () => {
  const hasProgress = messages.value.some((m) => m.sender === 'user')
  if (hasProgress && !completed.value && !finishing.value) {
    try {
      await ElMessageBox.confirm(
        '当前模拟面试尚未结束，离开页面将中断本次对话进度，确定离开吗？',
        '提示',
        { confirmButtonText: '确认离开', cancelButtonText: '继续面试', type: 'warning' }
      )
      return true
    } catch {
      return false
    }
  }
  return true
})

onBeforeUnmount(() => {
  stopTimer()
  asrClient.stop()
  stopSpeech()
  frontendAudioCache.forEach((url) => URL.revokeObjectURL(url))
  frontendAudioCache.clear()
})

async function startSession() {
  if (starting.value || submitting.value || finishing.value || fillingDemo.value) return
  starting.value = true
  sessionId.value = ''
  messages.value = []
  completed.value = false
  clearAnswer()

  let payload: Record<string, any> = {
    roleCode: roleCode.value,
    difficulty: 'MEDIUM',
    maxQuestions: 3,
    resumeText: ''
  }

  const saved = sessionStorage.getItem('interview_config')
  if (saved) {
    try {
      const parsed = JSON.parse(saved)
      payload = { ...payload, ...parsed }
      if (parsed.voice) {
        selectedVoice.value = parsed.voice
      }
      if (route.query.role) {
        payload.roleCode = String(route.query.role)
      }
    } catch {
      // ignore invalid storage
    }
  }

  try {
    const startKey = Array.from(crypto.getRandomValues(new Uint8Array(16)), b => b.toString(16).padStart(2, '0')).join('')
    const { data } = await axios.post('/api/interviews/start', payload, {
      headers: { 'Idempotency-Key': startKey }
    })
    sessionId.value = data.sessionId
    roleCode.value = data.roleCode
    roleName.value = data.roleName
    turnIndex.value = data.turnIndex
    currentQuestionIndex.value = data.currentQuestionIndex
    maxQuestions.value = data.maxQuestions
    currentQuestionType.value = data.questionType

    const opening = `${data.interviewerReply}\n\n${data.nextQuestion}`
    messages.value.push({
      sender: 'ai',
      content: opening,
      badge: data.questionType === 'RESUME' ? '简历定向开场' : '第 1 题',
      badgeType: data.questionType === 'RESUME' ? 'danger' : 'primary',
      ragSources: data.ragSources
    })
    scrollToBottom()
    speakText(data.nextQuestion)
  } catch (err: any) {
    ElMessage.error(err?.response?.data?.error || '启动面试失败，请确认后端服务已启动（端口 8080）')
  } finally {
    starting.value = false
  }
}

async function toggleRecording() {
  if (isRecording.value) {
    stopRecording()
  } else {
    stopSpeech()
    asrError.value = ''
    partialText.value = ''
    recordSeconds.value = 0
    isRecording.value = true
    startTimer()

    await asrClient.start({
      onStatus: (s) => { asrStatus.value = s },
      onVolume: (v) => { volumeLevel.value = v },
      onPartial: (text) => { partialText.value = text },
      onFinal: (text, words) => {
        partialText.value = ''
        if (text) {
          answerText.value = answerText.value ? `${answerText.value}${text}` : text
        }
        if (words.length > 0) {
          collectedWordTokens.value.push(...words)
        }
      },
      onError: (msg) => {
        asrError.value = msg
        asrStatus.value = '实时语音不可用，已为您保留文字输入模式'
        stopRecording()
      }
    })
  }
}

function stopRecording() {
  const dur = asrClient.stop()
  if (dur > 0) {
    audioDurationMs.value += dur
  }
  isRecording.value = false
  volumeLevel.value = 0
  stopTimer()
  if (partialText.value) {
    answerText.value = answerText.value ? `${answerText.value}${partialText.value}` : partialText.value
    partialText.value = ''
  }
  asrStatus.value = '录音已结束，核对内容后点击「提交本轮回答」'
}

async function submitAnswer() {
  if (!sessionId.value || submitting.value || completed.value || starting.value || finishing.value || fillingDemo.value) return
  if (isRecording.value) {
    stopRecording()
  }
  if (!answerText.value.trim()) return
  stopSpeech()
  const text = answerText.value.trim()
  const mode = collectedWordTokens.value.length > 0 || audioDurationMs.value > 0 ? 'VOICE' : 'TEXT'

  messages.value.push({
    sender: 'user',
    content: text,
    badge: mode === 'VOICE' ? `语音作答 ${Math.max(1, Math.round(audioDurationMs.value / 1000))}s` : '文字作答',
    badgeType: 'info'
  })
  submitting.value = true
  scrollToBottom()

  try {
    const { data } = await axios.post(`/api/interviews/${sessionId.value}/answer`, {
      turnIndex: turnIndex.value,
      answerText: text,
      answerMode: mode,
      audioDurationMs: audioDurationMs.value,
      wordTokens: collectedWordTokens.value
    }, { timeout: 45000 })

    clearAnswer()
    turnIndex.value = data.turnIndex
    currentQuestionIndex.value = data.currentQuestionIndex
    maxQuestions.value = data.maxQuestions
    currentQuestionType.value = data.questionType
    completed.value = Boolean(data.completed)

    const aiText = data.nextQuestion
      ? `${data.interviewerReply}\n\n${data.nextQuestion}`
      : data.interviewerReply

    messages.value.push({
      sender: 'ai',
      content: aiText,
      badge: data.completed
        ? '面试结束'
        : data.questionType === 'FOLLOW_UP'
          ? '动态深挖追问'
          : `第 ${data.currentQuestionIndex} 题`,
      badgeType: data.completed ? 'success' : data.questionType === 'FOLLOW_UP' ? 'warning' : 'primary',
      ragSources: data.ragSources
    })
    scrollToBottom()
    speakText(aiText)

    if (data.completed) {
      await finishInterview()
    }
  } catch (err: any) {
    // 回滚刚才乐观插入的用户气泡，保留输入框内容以便直接重试
    if (messages.value.length > 0 && messages.value[messages.value.length - 1].sender === 'user') {
      messages.value.pop()
    }
    const status = err?.response?.status
    const isTransient = !status || status === 502 || status === 503 || status === 504 || err?.code === 'ECONNABORTED'
    ElMessage.error(
      err?.response?.data?.error ||
        (isTransient
          ? 'AI 服务短暂繁忙或网络波动，你的回答已保留在输入框，请点击「提交本轮回答」重试'
          : '提交回答失败，请重试')
    )
  } finally {
    submitting.value = false
  }
}

async function finishInterview() {
  if (!sessionId.value || finishing.value || (submitting.value && !completed.value) || fillingDemo.value) return
  if (isRecording.value) {
    stopRecording()
  }
  stopSpeech()
  const hasUserAnswer = messages.value.some((m) => m.sender === 'user')
  if (!hasUserAnswer && !completed.value) {
    ElMessage.warning('请至少回答 1 道题后再生成评估报告哦')
    return
  }
  finishing.value = true
  const loadingOverlay = ElLoading.service({
    lock: true,
    text: '正在结合本地 RAG 考点与语音特征生成五维评估报告，约需 3–5 秒...',
    background: 'rgba(248, 246, 240, 0.86)'
  })
  try {
    const { data } = await axios.post(`/api/interviews/${sessionId.value}/finish`, {}, { timeout: 30000 })
    if (data && data.sessionId) {
      cacheGeneratedReport(data)
    }
    completed.value = true
    ElMessage.success('多维度评估报告已生成！')
    router.push(`/report/${sessionId.value}`)
  } catch (err: any) {
    ElMessage.error(err?.response?.data?.error || '生成评估报告失败，请稍后重试')
  } finally {
    loadingOverlay.close()
    finishing.value = false
  }
}

function goToReport() {
  if (sessionId.value) {
    router.push(`/report/${sessionId.value}`)
  }
}

function restartSession() {
  stopRecording()
  stopSpeech()
  startSession()
}

function clearAnswer() {
  answerText.value = ''
  partialText.value = ''
  audioDurationMs.value = 0
  collectedWordTokens.value = []
}

async function fillDemoAnswer() {
  if (!sessionId.value || completed.value || fillingDemo.value || submitting.value || finishing.value) return
  fillingDemo.value = true
  try {
    const { data } = await axios.get<{ answer?: string }>(`/api/interviews/${sessionId.value}/demo-answer`, {
      params: { turnIndex: turnIndex.value }, timeout: 15000
    })
    if (data?.answer) {
      answerText.value = data.answer
    }
  } catch (err: any) {
    ElMessage.error(err?.response?.data?.error || '获取参考回答失败')
  } finally {
    fillingDemo.value = false
  }
}

function startTimer() {
  stopTimer()
  timerHandle = window.setInterval(() => {
    recordSeconds.value += 1
  }, 1000)
}

function stopTimer() {
  if (timerHandle !== null) {
    clearInterval(timerHandle)
    timerHandle = null
  }
}

function speakText(text: string) {
  if (!ttsEnabled.value || !text) return
  stopSpeech()

  const reqId = ++ttsRequestSeq
  const voice = selectedVoice.value
  const cleanText = text.trim().slice(0, 600)
  const base = getSavedServerUrl()
  const streamUrl = `${base}/api/tts/stream?voice=${encodeURIComponent(voice)}&text=${encodeURIComponent(cleanText)}`

  isTtsLoading.value = true
  activeReplayText.value = text

  const audio = new Audio()
  audio.preload = 'none'
  audio.src = streamUrl
  currentAudio = audio

  audio.onplaying = () => {
    if (reqId !== ttsRequestSeq) return
    isTtsLoading.value = false
    activeReplayText.value = ''
    isAiSpeaking.value = true
  }

  audio.onended = () => {
    if (reqId !== ttsRequestSeq) return
    isTtsLoading.value = false
    activeReplayText.value = ''
    isAiSpeaking.value = false
  }

  let fallbackTriggered = false
  const triggerFallbackOnce = () => {
    if (reqId !== ttsRequestSeq || fallbackTriggered) return
    fallbackTriggered = true
    isTtsLoading.value = false
    activeReplayText.value = ''
    isAiSpeaking.value = false
    fallbackBrowserSpeak(cleanText, reqId)
  }

  audio.onerror = triggerFallbackOnce

  audio.play().catch(triggerFallbackOnce)
}

function fallbackBrowserSpeak(text: string, reqId: number) {
  if (reqId !== ttsRequestSeq || !ttsEnabled.value) return
  if (typeof window !== 'undefined' && 'speechSynthesis' in window) {
    try {
      const utter = new SpeechSynthesisUtterance(text)
      utter.lang = 'zh-CN'
      utter.rate = 1.05
      utter.onstart = () => { if (reqId === ttsRequestSeq) isAiSpeaking.value = true }
      utter.onend = () => { if (reqId === ttsRequestSeq) isAiSpeaking.value = false }
      window.speechSynthesis.speak(utter)
    } catch {
      isAiSpeaking.value = false
    }
  }
}

function stopSpeech() {
  ttsRequestSeq += 1
  isTtsLoading.value = false
  activeReplayText.value = ''
  isAiSpeaking.value = false
  if (ttsAbortController) {
    try { ttsAbortController.abort() } catch {}
    ttsAbortController = null
  }
  if (currentAudio) {
    try {
      currentAudio.pause()
      currentAudio.removeAttribute('src')
      currentAudio.load()
    } catch {}
    currentAudio = null
  }
  if (typeof window !== 'undefined' && 'speechSynthesis' in window) {
    window.speechSynthesis.cancel()
  }
}

async function scrollToBottom() {
  await nextTick()
  if (chatContainerRef.value) {
    chatContainerRef.value.scrollTop = chatContainerRef.value.scrollHeight
  }
}
</script>

<style scoped>
.studio-header {
  background: var(--paper-pure);
  border: 1px solid var(--paper-border);
  border-top: 3px solid var(--cobalt);
  border-radius: 6px;
  padding: 14px 20px;
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
}
.header-left,
.header-right {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}
.live-badge {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  font-weight: 600;
  padding: 3px 10px;
  border-radius: 3px;
  background: #F0FDF4;
  border: 1px solid #BBF7D0;
  color: #15803D;
}
.live-badge.finished {
  background: var(--paper-subtle);
  border-color: var(--paper-border);
  color: var(--ink-secondary);
}
.live-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: currentColor;
}
.studio-title {
  margin: 0;
  font-family: var(--font-serif);
  font-weight: 900;
  font-size: 18px;
  color: var(--ink-primary);
}
.progress-pill {
  font-size: 12px;
  font-weight: 600;
  padding: 3px 10px;
  border-radius: 3px;
  background: var(--cobalt-soft);
  color: var(--cobalt);
}
.mode-pill {
  font-size: 12px;
  padding: 3px 10px;
  border-radius: 3px;
  font-weight: 600;
}
.mode-pill.warn {
  background: #FFFBEB;
  border: 1px solid #FDE68A;
  color: #B45309;
}
.mode-pill.danger {
  background: #FEF2F2;
  border: 1px solid #FECACA;
  color: #B91C1C;
}
.chat-panel,
.console-panel {
  background: var(--paper-pure);
  border-radius: 6px;
  border: 1px solid var(--paper-border);
  overflow: hidden;
}
.interviewer-banner {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 14px 20px;
  background: var(--paper-card);
  border-bottom: 1px solid var(--paper-border);
}
.avatar-wrap {
  position: relative;
  width: 42px;
  height: 42px;
  flex-shrink: 0;
}
.avatar-core {
  position: relative;
  z-index: 2;
  width: 42px;
  height: 42px;
  border-radius: 4px;
  background: var(--cobalt);
  color: #F8F6F0;
  font-family: var(--font-serif);
  font-weight: 900;
  font-size: 19px;
  display: flex;
  align-items: center;
  justify-content: center;
}
.avatar-ring {
  position: absolute;
  inset: -4px;
  border-radius: 6px;
  border: 1.5px solid var(--cobalt);
  opacity: 0;
}
.avatar-wrap.speaking .avatar-ring {
  opacity: 1;
  animation: pulseRing 1.4s infinite ease-out;
}
@keyframes pulseRing {
  0% { transform: scale(0.95); opacity: 0.85; }
  100% { transform: scale(1.18); opacity: 0; }
}
.interviewer-info {
  flex: 1;
}
.interviewer-name {
  display: flex;
  align-items: center;
  gap: 8px;
  font-family: var(--font-serif);
  font-weight: 900;
  font-size: 15px;
  color: var(--ink-primary);
}
.voice-chip {
  font-family: var(--font-sans);
  font-size: 11px;
  font-weight: 600;
  padding: 2px 8px;
  border-radius: 3px;
  background: var(--cobalt-soft);
  color: var(--cobalt);
}
.interviewer-state {
  font-size: 12.5px;
  color: var(--ink-muted);
  margin-top: 2px;
}
.wave-bars {
  display: flex;
  align-items: center;
  gap: 3px;
  height: 20px;
}
.wave-bars span {
  width: 3px;
  height: 5px;
  border-radius: 2px;
  background: var(--cobalt);
  opacity: 0.25;
}
.wave-bars.active span {
  opacity: 1;
  animation: soundWave 0.9s infinite ease-in-out;
}
.wave-bars.active span:nth-child(2) { animation-delay: 0.15s; }
.wave-bars.active span:nth-child(3) { animation-delay: 0.3s; }
.wave-bars.active span:nth-child(4) { animation-delay: 0.45s; }
.wave-bars.active span:nth-child(5) { animation-delay: 0.6s; }
@keyframes soundWave {
  0%, 100% { height: 5px; }
  50% { height: 20px; }
}
.chat-list {
  height: 515px;
  overflow-y: auto;
  padding: 22px;
  display: flex;
  flex-direction: column;
  gap: 18px;
  background: var(--paper-pure);
}
.chat-item {
  display: flex;
  flex-direction: column;
  max-width: 90%;
}
.chat-item.ai { align-self: flex-start; }
.chat-item.user { align-self: flex-end; align-items: flex-end; }
.chat-meta {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 6px;
  font-size: 12px;
  color: var(--ink-muted);
}
.msg-badge {
  font-size: 11px;
  padding: 1px 8px;
  border-radius: 3px;
  font-weight: 600;
}
.msg-badge.primary { background: var(--cobalt-soft); color: var(--cobalt); }
.msg-badge.warning { background: #FFFBEB; color: #B45309; border: 1px solid #FDE68A; }
.msg-badge.danger { background: #FEF2F2; color: #B91C1C; border: 1px solid #FECACA; }
.msg-badge.success { background: #F0FDF4; color: #15803D; border: 1px solid #BBF7D0; }
.msg-badge.info { background: var(--paper-subtle); color: var(--ink-secondary); }
.replay-btn {
  border: none;
  background: transparent;
  color: var(--cobalt);
  font-size: 12px;
  cursor: pointer;
  padding: 0 4px;
}
.replay-btn:hover { text-decoration: underline; }
.chat-bubble {
  padding: 14px 18px;
  border-radius: 6px;
  line-height: 1.8;
  white-space: pre-wrap;
  font-size: 14px;
}
.chat-item.ai .chat-bubble {
  background: var(--paper-card);
  border: 1px solid var(--paper-border);
  border-left: 3px solid var(--cobalt);
  color: var(--ink-primary);
}
.chat-item.user .chat-bubble {
  background: var(--cobalt);
  color: #F8F6F0;
}
.thinking-bubble {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  color: var(--ink-secondary) !important;
}
.typing-dots {
  display: inline-flex;
  gap: 4px;
}
.typing-dots i {
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: var(--cobalt);
  animation: dotBounce 1.2s infinite ease-in-out;
}
.typing-dots i:nth-child(2) { animation-delay: 0.2s; }
.typing-dots i:nth-child(3) { animation-delay: 0.4s; }
@keyframes dotBounce {
  0%, 80%, 100% { transform: scale(0.6); opacity: 0.35; }
  40% { transform: scale(1); opacity: 1; }
}
.rag-chips {
  margin-top: 8px;
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
}
.rag-label {
  font-size: 11.5px;
  color: var(--ink-muted);
  font-weight: 600;
}
.rag-pill {
  font-size: 11.5px;
  padding: 2px 8px;
  border-radius: 3px;
  background: var(--paper-subtle);
  border: 1px solid var(--paper-border);
  color: var(--cobalt);
  cursor: help;
}
.console-panel {
  padding: 18px 20px 20px;
}
.console-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding-bottom: 12px;
  margin-bottom: 16px;
  border-bottom: 1px solid var(--paper-border);
}
.console-title {
  font-family: var(--font-serif);
  font-size: 16px;
  font-weight: 900;
  color: var(--ink-primary);
}
.voice-stage {
  background: var(--paper-card);
  border: 1px solid var(--paper-border);
  border-radius: 6px;
  padding: 16px;
  margin-bottom: 16px;
}
.mic-hero-btn {
  width: 100%;
  border: none;
  border-radius: 4px;
  padding: 15px 14px;
  cursor: pointer;
  color: #F8F6F0;
  background: var(--cobalt);
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
  transition: background 0.18s ease;
}
.mic-hero-btn:hover:not(:disabled) {
  background: var(--cobalt-dark);
}
.mic-hero-btn:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}
.mic-hero-btn.recording {
  background: #B91C1C;
  box-shadow: 0 0 0 4px rgba(185, 28, 28, 0.16);
}
.mic-text { font-size: 14.5px; font-weight: 700; letter-spacing: 0.03em; }
.mic-sub { font-size: 11.5px; opacity: 0.85; }
.mic-visualizer {
  margin: 14px 0 10px;
  height: 32px;
  display: flex;
  align-items: flex-end;
  justify-content: center;
  gap: 5px;
}
.viz-bar {
  width: 5px;
  border-radius: 2px;
  background: var(--cobalt);
  transition: height 0.08s linear;
}
.voice-status-line {
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-size: 12px;
  color: var(--ink-secondary);
}
.rec-pill {
  color: #B91C1C;
  font-weight: 700;
}
.partial-banner {
  margin-top: 10px;
  padding: 9px 12px;
  border-radius: 4px;
  background: var(--cobalt-soft);
  border: 1px dashed var(--cobalt-border);
  font-size: 13px;
  color: var(--ink-primary);
}
.partial-label {
  font-weight: 700;
  color: var(--cobalt);
}
.editor-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-size: 12px;
  color: var(--ink-secondary);
  margin-bottom: 6px;
}
.console-footer {
  margin-top: 14px;
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 10px;
}
.stat-text {
  font-size: 12px;
  color: var(--ink-muted);
}
.submit-btn {
  border: none;
  border-radius: 4px;
  padding: 10px 18px;
  font-size: 13.5px;
  font-weight: 600;
  color: #F8F6F0;
  background: var(--ink-primary);
  cursor: pointer;
  transition: background 0.18s ease;
}
.submit-btn:hover:not(:disabled) {
  background: var(--cobalt);
}
.submit-btn:disabled {
  opacity: 0.4;
  cursor: not-allowed;
}
</style>
