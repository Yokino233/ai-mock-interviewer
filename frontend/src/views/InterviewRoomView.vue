<template>
  <div class="studio-wrap">
    <!-- 顶部深色面试舱状态栏 -->
    <div class="studio-header">
      <div class="header-left">
        <div class="live-badge" :class="{ finished: completed }">
          <span class="live-dot"></span>
          {{ completed ? '面试已结束' : '面试进行中' }}
        </div>
        <div class="studio-title">{{ roleName }}</div>
        <span class="progress-pill">第 {{ currentQuestionIndex }} / {{ maxQuestions }} 题</span>
        <span v-if="currentQuestionType === 'FOLLOW_UP'" class="mode-pill warn">动态深挖追问</span>
        <span v-else-if="currentQuestionType === 'RESUME'" class="mode-pill danger">简历定向深挖</span>
      </div>

      <div class="header-right">
        <el-select v-model="selectedVoice" size="small" style="width: 150px;" title="切换面试官真人音色">
          <el-option label="女声·龙小淳" value="longxiaochun" />
          <el-option label="男声·龙诚" value="longcheng" />
          <el-option label="架构师·龙书" value="longshu" />
          <el-option label="女声·龙婉" value="longwan" />
        </el-select>
        <el-switch v-model="ttsEnabled" active-text="真人播报" inline-prompt />
        <el-button v-if="sessionId && !completed" type="danger" plain size="small" :loading="finishing" @click="finishInterview">
          结束并生成报告
        </el-button>
        <el-button v-if="completed && sessionId" type="success" size="small" @click="goToReport">
          查看评估报告
        </el-button>
        <el-button size="small" @click="restartSession">重开一场</el-button>
      </div>
    </div>

    <el-row :gutter="20" style="margin-top: 18px;">
      <!-- 左侧：面试官状态 + 沉浸式对话流 -->
      <el-col :span="15">
        <div class="chat-panel">
          <!-- AI 面试官动态播报条 -->
          <div class="interviewer-banner">
            <div class="avatar-wrap" :class="{ speaking: isAiSpeaking, thinking: starting || submitting }">
              <div class="avatar-ring"></div>
              <div class="avatar-core">AI</div>
            </div>
            <div class="interviewer-info">
              <div class="interviewer-name">
                <span>AI 技术面试官</span>
                <span class="voice-chip">CosyVoice 拟真语音</span>
              </div>
              <div class="interviewer-state">
                <template v-if="starting || submitting">正在结合本地 RAG 知识库思考下一轮问题...</template>
                <template v-else-if="isTtsLoading">正在合成真人语音，请稍候...</template>
                <template v-else-if="isAiSpeaking">正在真人语音提问中，点击右侧按钮可随时打断并开始作答</template>
                <template v-else-if="isRecording">正在认真聆听你的回答...</template>
                <template v-else>等待你作答，可随时开口或文字回复</template>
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
                  {{ isTtsLoading && activeReplayText === msg.content ? '⏳ 合成中...' : '🔊 重播' }}
                </button>
              </div>
              <div class="chat-bubble">{{ msg.content }}</div>

              <div v-if="msg.ragSources && msg.ragSources.length > 0" class="rag-chips">
                <span class="rag-label">📚 命中本地知识库：</span>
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
          </div>
        </div>
      </el-col>

      <!-- 右侧：多模态语音与文本控制台 -->
      <el-col :span="9">
        <div class="console-panel">
          <div class="console-head">
            <span class="console-title">多模态作答控制台</span>
            <el-radio-group v-model="inputMode" size="small">
              <el-radio-button value="VOICE">🎙️ 实时语音</el-radio-button>
              <el-radio-button value="TEXT">⌨️ 文字模式</el-radio-button>
            </el-radio-group>
          </div>

          <!-- 语音采集舱 -->
          <div v-if="inputMode === 'VOICE'" class="voice-stage">
            <button
              type="button"
              class="mic-hero-btn"
              :class="{ recording: isRecording }"
              :disabled="completed || submitting || starting"
              @click="toggleRecording"
            >
              <span class="mic-icon">{{ isRecording ? '⏹' : '🎙️' }}</span>
              <span class="mic-text">
                {{ isRecording ? `正在录音 ${recordSeconds}s · 点击结束` : '点击开始语音作答' }}
              </span>
              <span class="mic-sub">阿里云 Paraformer 实时语音识别</span>
            </button>

            <!-- 多柱实时麦克风音量频谱 -->
            <div class="mic-visualizer">
              <div
                v-for="n in 16"
                :key="n"
                class="viz-bar"
                :style="{
                  height: isRecording
                    ? `${Math.max(14, Math.min(100, volumeLevel * (0.45 + ((n * 19) % 10) / 11)))}%`
                    : '14%',
                  opacity: isRecording ? 0.95 : 0.25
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

          <!-- 统一可编辑回答区 -->
          <div class="editor-section">
            <div class="editor-head">
              <span>本轮回答内容（语音识别自动写入，提交前可自由补充）</span>
              <el-button link type="info" size="small" @click="clearAnswer" :disabled="isRecording">清空</el-button>
            </div>
            <el-input
              v-model="answerText"
              type="textarea"
              :rows="7"
              :disabled="completed"
              placeholder="点击上方麦克风直接开口作答，或在此输入你的回答内容..."
            />
          </div>

          <div class="console-footer">
            <div class="stat-text">
              字数 <strong>{{ answerText.trim().length }}</strong>
              <template v-if="collectedWordTokens.length > 0">
                · 已采集 <strong>{{ collectedWordTokens.length }}</strong> 个词级时间戳
              </template>
            </div>
            <button
              type="button"
              class="submit-btn"
              :disabled="completed || isRecording || submitting || !answerText.trim()"
              @click="submitAnswer"
            >
              {{ submitting ? '面试官思考中...' : '提交本轮回答 →' }}
            </button>
          </div>
        </div>
      </el-col>
    </el-row>
  </div>
</template>

<script setup lang="ts">
import { nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import axios from 'axios'
import { ElMessage } from 'element-plus'
import { RealtimeAsrClient, type WordToken } from '../utils/audioRecorder'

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
const currentQuestionIndex = ref(1)
const maxQuestions = ref(3)
const currentQuestionType = ref('MAIN')
const completed = ref(false)

const starting = ref(false)
const submitting = ref(false)
const finishing = ref(false)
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
const asrStatus = ref('点击麦克风开口作答，或随时切换文字模式')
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

onMounted(() => {
  startSession()
})

onBeforeUnmount(() => {
  stopTimer()
  asrClient.stop()
  stopSpeech()
  frontendAudioCache.forEach((url) => URL.revokeObjectURL(url))
  frontendAudioCache.clear()
})

async function startSession() {
  starting.value = true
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
    const { data } = await axios.post('/api/interviews/start', payload)
    sessionId.value = data.sessionId
    roleCode.value = data.roleCode
    roleName.value = data.roleName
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
      onStatus: (s) => {
        asrStatus.value = s
      },
      onVolume: (v) => {
        volumeLevel.value = v
      },
      onPartial: (text) => {
        partialText.value = text
      },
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
  if (!sessionId.value || !answerText.value.trim()) return
  const text = answerText.value.trim()
  const mode = collectedWordTokens.value.length > 0 || audioDurationMs.value > 0 ? 'VOICE' : 'TEXT'

  messages.value.push({
    sender: 'user',
    content: text,
    badge: mode === 'VOICE' ? `语音作答 ${Math.max(1, Math.round(audioDurationMs.value / 1000))}s` : '文字作答',
    badgeType: 'info'
  })
  scrollToBottom()

  submitting.value = true
  try {
    const { data } = await axios.post(`/api/interviews/${sessionId.value}/answer`, {
      answerText: text,
      answerMode: mode,
      audioDurationMs: audioDurationMs.value,
      wordTokens: collectedWordTokens.value
    })

    clearAnswer()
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
    ElMessage.error(err?.response?.data?.error || '提交回答失败，请重试')
  } finally {
    submitting.value = false
  }
}

async function finishInterview() {
  if (!sessionId.value) return
  finishing.value = true
  try {
    await axios.post(`/api/interviews/${sessionId.value}/finish`)
    completed.value = true
    ElMessage.success('多维度评估报告已生成！')
    router.push(`/report/${sessionId.value}`)
  } catch (err: any) {
    ElMessage.error(err?.response?.data?.error || '生成评估报告失败')
  } finally {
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

/**
 * 优先调用后端阿里云百炼 CosyVoice v2 神经拟真语音合成；
 * 使用 AbortController + 请求序号严格防止连点重叠发声，并缓存已合成音频实现 0ms 重播。
 */
async function speakText(text: string) {
  if (!ttsEnabled.value || !text) return
  stopSpeech()

  const reqId = ++ttsRequestSeq
  const voice = selectedVoice.value
  const cacheKey = `${voice}::${text}`
  const cachedUrl = frontendAudioCache.get(cacheKey)

  if (cachedUrl) {
    playAudioUrl(cachedUrl, reqId)
    return
  }

  isTtsLoading.value = true
  activeReplayText.value = text
  const controller = new AbortController()
  ttsAbortController = controller

  try {
    const resp = await axios.post(
      '/api/tts/speak',
      { text, voice },
      { responseType: 'blob', timeout: 15000, signal: controller.signal }
    )
    if (reqId !== ttsRequestSeq) return

    if (resp.status === 200 && resp.data && resp.data.size > 0) {
      const url = URL.createObjectURL(resp.data)
      if (frontendAudioCache.size > 30) {
        const firstKey = frontendAudioCache.keys().next().value
        if (firstKey) {
          const oldUrl = frontendAudioCache.get(firstKey)
          if (oldUrl) URL.revokeObjectURL(oldUrl)
          frontendAudioCache.delete(firstKey)
        }
      }
      frontendAudioCache.set(cacheKey, url)
      isTtsLoading.value = false
      activeReplayText.value = ''
      playAudioUrl(url, reqId)
      return
    }
  } catch (err: any) {
    if (axios.isCancel(err) || err?.name === 'CanceledError' || reqId !== ttsRequestSeq) {
      return
    }
  } finally {
    if (reqId === ttsRequestSeq) {
      isTtsLoading.value = false
      activeReplayText.value = ''
    }
  }

  if (reqId !== ttsRequestSeq) return

  // 降级：浏览器内置语音合成
  if (typeof window !== 'undefined' && 'speechSynthesis' in window) {
    try {
      const utter = new SpeechSynthesisUtterance(text)
      utter.lang = 'zh-CN'
      utter.rate = 1.05
      utter.onstart = () => {
        if (reqId === ttsRequestSeq) isAiSpeaking.value = true
      }
      utter.onend = () => {
        if (reqId === ttsRequestSeq) isAiSpeaking.value = false
      }
      window.speechSynthesis.speak(utter)
    } catch {
      isAiSpeaking.value = false
    }
  }
}

function playAudioUrl(url: string, reqId: number) {
  if (reqId !== ttsRequestSeq) return
  const audio = new Audio(url)
  currentAudio = audio
  isAiSpeaking.value = true
  audio.onended = () => {
    if (reqId === ttsRequestSeq) isAiSpeaking.value = false
  }
  audio.onerror = () => {
    if (reqId === ttsRequestSeq) isAiSpeaking.value = false
  }
  audio.play().catch(() => {
    if (reqId === ttsRequestSeq) isAiSpeaking.value = false
  })
}

function stopSpeech() {
  ttsRequestSeq += 1
  isTtsLoading.value = false
  activeReplayText.value = ''
  isAiSpeaking.value = false
  if (ttsAbortController) {
    try {
      ttsAbortController.abort()
    } catch {
      // ignore
    }
    ttsAbortController = null
  }
  if (currentAudio) {
    try {
      currentAudio.pause()
      currentAudio.currentTime = 0
    } catch {
      // ignore
    }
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
  background: linear-gradient(135deg, #0f172a 0%, #1e293b 100%);
  color: #f8fafc;
  padding: 14px 20px;
  border-radius: 16px;
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
  box-shadow: 0 10px 25px rgba(15, 23, 42, 0.14);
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
  padding: 4px 10px;
  border-radius: 999px;
  background: rgba(16, 185, 129, 0.18);
  color: #6ee7b7;
}
.live-badge.finished {
  background: rgba(148, 163, 184, 0.2);
  color: #cbd5e1;
}
.live-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: currentColor;
}
.studio-title {
  font-size: 16px;
  font-weight: 700;
}
.progress-pill {
  font-size: 12px;
  padding: 3px 10px;
  border-radius: 999px;
  background: rgba(59, 130, 246, 0.22);
  color: #93c5fd;
}
.mode-pill {
  font-size: 12px;
  padding: 3px 10px;
  border-radius: 999px;
  font-weight: 600;
}
.mode-pill.warn {
  background: rgba(245, 158, 11, 0.22);
  color: #fcd34d;
}
.mode-pill.danger {
  background: rgba(244, 63, 94, 0.22);
  color: #fda4af;
}
.chat-panel,
.console-panel {
  background: #ffffff;
  border-radius: 18px;
  border: 1px solid #e2e8f0;
  box-shadow: 0 10px 30px rgba(15, 23, 42, 0.05);
  overflow: hidden;
}
.interviewer-banner {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 14px 20px;
  background: linear-gradient(90deg, #eff6ff 0%, #f5f3ff 100%);
  border-bottom: 1px solid #e2e8f0;
}
.avatar-wrap {
  position: relative;
  width: 46px;
  height: 46px;
  flex-shrink: 0;
}
.avatar-core {
  position: relative;
  z-index: 2;
  width: 46px;
  height: 46px;
  border-radius: 14px;
  background: linear-gradient(135deg, #2563eb 0%, #7c3aed 100%);
  color: #ffffff;
  font-weight: 800;
  font-size: 16px;
  display: flex;
  align-items: center;
  justify-content: center;
}
.avatar-ring {
  position: absolute;
  inset: -4px;
  border-radius: 18px;
  border: 2px solid rgba(79, 70, 229, 0.45);
  opacity: 0;
}
.avatar-wrap.speaking .avatar-ring {
  opacity: 1;
  animation: pulseRing 1.4s infinite ease-out;
}
@keyframes pulseRing {
  0% { transform: scale(0.95); opacity: 0.9; }
  100% { transform: scale(1.22); opacity: 0; }
}
.interviewer-info {
  flex: 1;
}
.interviewer-name {
  display: flex;
  align-items: center;
  gap: 8px;
  font-weight: 700;
  font-size: 14.5px;
  color: #0f172a;
}
.voice-chip {
  font-size: 11px;
  font-weight: 600;
  padding: 2px 8px;
  border-radius: 999px;
  background: rgba(79, 70, 229, 0.12);
  color: #4f46e5;
}
.interviewer-state {
  font-size: 12px;
  color: #64748b;
  margin-top: 2px;
}
.wave-bars {
  display: flex;
  align-items: center;
  gap: 3px;
  height: 22px;
}
.wave-bars span {
  width: 3px;
  height: 6px;
  border-radius: 3px;
  background: #6366f1;
  opacity: 0.3;
  transition: height 0.2s ease;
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
  0%, 100% { height: 6px; }
  50% { height: 22px; }
}
.chat-list {
  height: 510px;
  overflow-y: auto;
  padding: 20px;
  display: flex;
  flex-direction: column;
  gap: 18px;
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
  color: #64748b;
}
.msg-badge {
  font-size: 11px;
  padding: 2px 8px;
  border-radius: 6px;
  font-weight: 600;
}
.msg-badge.primary { background: #dbeafe; color: #1d4ed8; }
.msg-badge.warning { background: #fef3c7; color: #b45309; }
.msg-badge.danger { background: #ffe4e6; color: #be123c; }
.msg-badge.success { background: #dcfce7; color: #15803d; }
.msg-badge.info { background: #f1f5f9; color: #475569; }
.replay-btn {
  border: none;
  background: transparent;
  color: #4f46e5;
  font-size: 11.5px;
  cursor: pointer;
  padding: 0 4px;
}
.replay-btn:hover { text-decoration: underline; }
.chat-bubble {
  padding: 14px 18px;
  border-radius: 14px;
  line-height: 1.7;
  white-space: pre-wrap;
  font-size: 14px;
}
.chat-item.ai .chat-bubble {
  background: #f8fafc;
  border: 1px solid #e2e8f0;
  color: #0f172a;
  border-top-left-radius: 4px;
}
.chat-item.user .chat-bubble {
  background: linear-gradient(135deg, #2563eb 0%, #4f46e5 100%);
  color: #ffffff;
  border-top-right-radius: 4px;
  box-shadow: 0 6px 16px rgba(37, 99, 235, 0.22);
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
  color: #059669;
  font-weight: 600;
}
.rag-pill {
  font-size: 11.5px;
  padding: 3px 9px;
  border-radius: 999px;
  background: #ecfdf5;
  border: 1px solid #a7f3d0;
  color: #047857;
  cursor: help;
}
.console-panel {
  padding: 18px 20px 20px;
}
.console-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 16px;
}
.console-title {
  font-size: 15px;
  font-weight: 700;
  color: #0f172a;
}
.voice-stage {
  background: #f8fafc;
  border: 1px solid #e2e8f0;
  border-radius: 14px;
  padding: 16px;
  margin-bottom: 16px;
}
.mic-hero-btn {
  width: 100%;
  border: none;
  border-radius: 14px;
  padding: 16px 14px;
  cursor: pointer;
  color: #ffffff;
  background: linear-gradient(135deg, #2563eb 0%, #6366f1 100%);
  box-shadow: 0 10px 22px rgba(37, 99, 235, 0.28);
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
  transition: all 0.2s ease;
}
.mic-hero-btn:hover:not(:disabled) {
  transform: translateY(-2px);
}
.mic-hero-btn:disabled {
  opacity: 0.55;
  cursor: not-allowed;
}
.mic-hero-btn.recording {
  background: linear-gradient(135deg, #ef4444 0%, #dc2626 100%);
  box-shadow: 0 0 0 6px rgba(239, 68, 68, 0.18);
}
.mic-icon { font-size: 22px; }
.mic-text { font-size: 15px; font-weight: 700; }
.mic-sub { font-size: 11.5px; opacity: 0.85; }
.mic-visualizer {
  margin: 14px 0 10px;
  height: 36px;
  display: flex;
  align-items: flex-end;
  justify-content: center;
  gap: 5px;
}
.viz-bar {
  width: 6px;
  border-radius: 4px;
  background: linear-gradient(180deg, #3b82f6 0%, #6366f1 100%);
  transition: height 0.08s linear;
}
.voice-status-line {
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-size: 12px;
  color: #475569;
}
.rec-pill {
  color: #dc2626;
  font-weight: 700;
}
.partial-banner {
  margin-top: 10px;
  padding: 9px 12px;
  border-radius: 10px;
  background: #eff6ff;
  border: 1px dashed #60a5fa;
  font-size: 13px;
  color: #1e3a8a;
}
.partial-label {
  font-weight: 700;
  color: #2563eb;
}
.editor-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-size: 12px;
  color: #475569;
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
  color: #64748b;
}
.submit-btn {
  border: none;
  border-radius: 10px;
  padding: 10px 18px;
  font-size: 13.5px;
  font-weight: 700;
  color: #ffffff;
  background: linear-gradient(135deg, #0f172a 0%, #334155 100%);
  cursor: pointer;
  transition: all 0.2s ease;
}
.submit-btn:hover:not(:disabled) {
  background: linear-gradient(135deg, #2563eb 0%, #4f46e5 100%);
}
.submit-btn:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}
</style>
