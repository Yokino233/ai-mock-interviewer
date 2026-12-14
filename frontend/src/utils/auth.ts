import axios from 'axios'
import { reactive } from 'vue'
import type { Router } from 'vue-router'

export interface AuthUser {
  id: string
  username: string
  nickname: string
  targetRole?: string
}

const TOKEN_KEY = 'ai_interviewer_token'
const USER_KEY = 'ai_interviewer_user'

function loadStoredUser(): AuthUser | null {
  try {
    const raw = localStorage.getItem(USER_KEY)
    return raw ? (JSON.parse(raw) as AuthUser) : null
  } catch {
    return null
  }
}

export const authState = reactive<{
  token: string
  user: AuthUser | null
}>({
  token: localStorage.getItem(TOKEN_KEY) || '',
  user: loadStoredUser()
})

export function isLoggedIn(): boolean {
  return Boolean(authState.token && authState.user)
}

export function setAuthSession(token: string, user: AuthUser) {
  authState.token = token
  authState.user = user
  localStorage.setItem(TOKEN_KEY, token)
  localStorage.setItem(USER_KEY, JSON.stringify(user))
}

export function clearAuthSession() {
  authState.token = ''
  authState.user = null
  localStorage.removeItem(TOKEN_KEY)
  localStorage.removeItem(USER_KEY)
}

let initialized = false

export function setupAxiosAuth(router: Router) {
  if (initialized) return
  initialized = true

  axios.interceptors.request.use((config) => {
    if (authState.token) {
      config.headers = config.headers || {}
      config.headers.Authorization = `Bearer ${authState.token}`
    }
    return config
  })

  axios.interceptors.response.use(
    (resp) => resp,
    (error) => {
      if (error?.response?.status === 401) {
        clearAuthSession()
        const currentPath = router.currentRoute.value.fullPath
        if (!currentPath.startsWith('/login')) {
          router.push({ path: '/login', query: { redirect: currentPath } })
        }
      }
      return Promise.reject(error)
    }
  )
}
