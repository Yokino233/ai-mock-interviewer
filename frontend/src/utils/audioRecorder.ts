export interface WordToken {
  text: string
  beginTimeMs: number
  endTimeMs: number
}

export interface AsrCallbacks {
  onStatus?: (status: string) => void
  onPartial?: (text: string) => void
  onFinal?: (text: string, words: WordToken[]) => void
  onVolume?: (level: number) => void
  onError?: (message: string) => void
}

/**
 * 浏览器端 16kHz / 16-bit / 单声道 PCM 实时采集器 + /ws/asr WebSocket 客户端。
 * 兼容 Chrome / Edge localhost 与 HTTPS 环境，自动将浏览器原生采样率（44.1kHz/48kHz）重采样至 16kHz。
 */
export class RealtimeAsrClient {
  private ws: WebSocket | null = null
  private audioCtx: AudioContext | null = null
  private mediaStream: MediaStream | null = null
  private sourceNode: MediaStreamAudioSourceNode | null = null
  private processorNode: ScriptProcessorNode | null = null
  private isRecording = false
  private startedAtMs = 0

  async start(callbacks: AsrCallbacks): Promise<void> {
    if (this.isRecording) return

    if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
      callbacks.onError?.('当前浏览器环境不支持麦克风采集（请确认使用 localhost 或 HTTPS 打开）')
      return
    }

    try {
      this.mediaStream = await navigator.mediaDevices.getUserMedia({
        audio: {
          channelCount: 1,
          echoCancellation: true,
          noiseSuppression: true,
          autoGainControl: true
        }
      })
    } catch (err: any) {
      callbacks.onError?.('无法获取麦克风权限：' + (err?.message || '请检查浏览器麦克风授权'))
      return
    }

    const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:'
    const wsUrl = `${protocol}//${window.location.host}/ws/asr`

    await new Promise<void>((resolve, reject) => {
      const ws = new WebSocket(wsUrl)
      ws.binaryType = 'arraybuffer'
      this.ws = ws

      ws.onopen = () => {
        ws.send(JSON.stringify({ action: 'start' }))
        this.startAudioCapture(callbacks)
        this.isRecording = true
        this.startedAtMs = Date.now()
        callbacks.onStatus?.('正在聆听，请直接说出你的回答...')
        resolve()
      }

      ws.onmessage = (event) => {
        try {
          const msg = JSON.parse(String(event.data))
          if (msg.type === 'PARTIAL') {
            callbacks.onPartial?.(msg.text || '')
          } else if (msg.type === 'FINAL') {
            callbacks.onFinal?.(msg.text || '', Array.isArray(msg.words) ? msg.words : [])
          } else if (msg.type === 'ERROR') {
            callbacks.onError?.(msg.message || '实时语音识别异常')
          } else if (msg.type === 'STARTED' || msg.type === 'READY') {
            callbacks.onStatus?.(msg.message || '语音通道已就绪')
          }
        } catch {
          // ignore non-json frames
        }
      }

      ws.onerror = () => {
        callbacks.onError?.('语音 WebSocket 连接失败，请确认后端已启动或切换文字模式')
        reject(new Error('WebSocket error'))
      }

      ws.onclose = () => {
        if (this.isRecording) {
          this.stopAudioNodes()
          this.isRecording = false
        }
      }
    }).catch(() => {
      this.stop()
    })
  }

  stop(): number {
    const durationMs = this.startedAtMs > 0 ? Date.now() - this.startedAtMs : 0
    this.isRecording = false
    this.startedAtMs = 0
    this.stopAudioNodes()

    if (this.ws) {
      try {
        if (this.ws.readyState === WebSocket.OPEN) {
          this.ws.send(JSON.stringify({ action: 'stop' }))
        }
        setTimeout(() => {
          try {
            this.ws?.close()
          } catch {
            // ignore
          }
          this.ws = null
        }, 400)
      } catch {
        this.ws = null
      }
    }
    return durationMs
  }

  private startAudioCapture(callbacks: AsrCallbacks) {
    if (!this.mediaStream) return
    const AudioCtx = window.AudioContext || (window as any).webkitAudioContext
    this.audioCtx = new AudioCtx()
    const inputSampleRate = this.audioCtx.sampleRate
    this.sourceNode = this.audioCtx.createMediaStreamSource(this.mediaStream)
    this.processorNode = this.audioCtx.createScriptProcessor(4096, 1, 1)

    this.processorNode.onaudioprocess = (event) => {
      if (!this.isRecording || !this.ws || this.ws.readyState !== WebSocket.OPEN) return
      const inputData = event.inputBuffer.getChannelData(0)

      // 计算实时音量 (0-100) 用于前端音频波形显示
      let sumSq = 0
      for (let i = 0; i < inputData.length; i++) {
        sumSq += inputData[i] * inputData[i]
      }
      const rms = Math.sqrt(sumSq / inputData.length)
      callbacks.onVolume?.(Math.min(100, Math.round(rms * 360)))

      const pcm16k = downsampleTo16kPcm(inputData, inputSampleRate)
      if (pcm16k.byteLength > 0) {
        this.ws.send(pcm16k)
      }
    }

    this.sourceNode.connect(this.processorNode)
    this.processorNode.connect(this.audioCtx.destination)
  }

  private stopAudioNodes() {
    try {
      this.processorNode?.disconnect()
      this.sourceNode?.disconnect()
      this.audioCtx?.close()
      this.mediaStream?.getTracks().forEach((t) => t.stop())
    } catch {
      // ignore cleanup errors
    }
    this.processorNode = null
    this.sourceNode = null
    this.audioCtx = null
    this.mediaStream = null
  }
}

function downsampleTo16kPcm(input: Float32Array, inputSampleRate: number): ArrayBuffer {
  const targetRate = 16000
  let samples: Float32Array

  if (inputSampleRate === targetRate) {
    samples = input
  } else {
    const ratio = inputSampleRate / targetRate
    const newLen = Math.floor(input.length / ratio)
    samples = new Float32Array(newLen)
    let offsetResult = 0
    let offsetBuffer = 0
    while (offsetResult < newLen) {
      const nextOffsetBuffer = Math.round((offsetResult + 1) * ratio)
      let accum = 0
      let count = 0
      for (let i = offsetBuffer; i < nextOffsetBuffer && i < input.length; i++) {
        accum += input[i]
        count++
      }
      samples[offsetResult] = count > 0 ? accum / count : 0
      offsetResult++
      offsetBuffer = nextOffsetBuffer
    }
  }

  const buffer = new ArrayBuffer(samples.length * 2)
  const view = new DataView(buffer)
  for (let i = 0; i < samples.length; i++) {
    const s = Math.max(-1, Math.min(1, samples[i]))
    view.setInt16(i * 2, s < 0 ? s * 0x8000 : s * 0x7fff, true)
  }
  return buffer
}
