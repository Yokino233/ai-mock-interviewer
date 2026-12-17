import axios from 'axios'

const SERVER_URL_KEY = 'ai_interviewer_server_url'

export function isDesktopApp(): boolean {
  return typeof navigator !== 'undefined' && navigator.userAgent.toLowerCase().includes('electron')
}

export function normalizeServerUrl(url: string): string {
  const trimmed = (url || '').trim().replace(/\/+$/, '')
  if (!trimmed) return ''
  if (/^https?:\/\//i.test(trimmed)) return trimmed
  return `http://${trimmed}`
}

export function getSavedServerUrl(): string {
  const saved = normalizeServerUrl(localStorage.getItem(SERVER_URL_KEY) || '')
  if (saved) return saved
  // Electron 桌面端默认直连本机 8080；浏览器开发模式保持空串走 Vite 代理
  return isDesktopApp() ? 'http://localhost:8080' : ''
}

export function setServerUrl(url: string): string {
  const clean = normalizeServerUrl(url)
  if (clean) {
    localStorage.setItem(SERVER_URL_KEY, clean)
  } else {
    localStorage.removeItem(SERVER_URL_KEY)
  }
  applyServerUrl()
  return getSavedServerUrl()
}

export function applyServerUrl() {
  const base = getSavedServerUrl()
  axios.defaults.baseURL = base
}

export function getAsrWsUrl(): string {
  const base = getSavedServerUrl()
  if (base) {
    const wsBase = base.replace(/^https:\/\//i, 'wss://').replace(/^http:\/\//i, 'ws://')
    return `${wsBase}/ws/asr`
  }
  const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:'
  return `${protocol}//${window.location.host}/ws/asr`
}
