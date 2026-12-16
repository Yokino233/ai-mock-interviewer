<template>
  <div class="auth-page">
    <div class="auth-card">
      <div class="auth-kicker">EDITION 2026 · MEMBER ACCESS</div>
      <div class="auth-brand">
        <div class="auth-seal">智</div>
        <h1>智面 · AI 模拟面试</h1>
        <p>登录个人账号，记录每一次思辨对话、五维能力剖析与长期成长轨迹。</p>
      </div>

      <el-tabs v-model="activeTab" stretch class="auth-tabs">
        <el-tab-pane label="账号登录" name="login">
          <el-form label-position="top" @submit.prevent="handleLogin">
            <el-form-item label="用户名">
              <el-input v-model="loginForm.username" placeholder="请输入用户名（如 demo）" size="large" />
            </el-form-item>
            <el-form-item label="密码">
              <el-input
                v-model="loginForm.password"
                type="password"
                show-password
                placeholder="请输入密码"
                size="large"
                @keyup.enter="handleLogin"
              />
            </el-form-item>
            <button type="submit" class="primary-btn" :disabled="loading">
              {{ loading ? '正在进入...' : '登录账号' }}
            </button>
          </el-form>
        </el-tab-pane>

        <el-tab-pane label="注册新账号" name="register">
          <el-form label-position="top" @submit.prevent="handleRegister">
            <el-form-item label="用户名（3–32 位）">
              <el-input v-model="registerForm.username" placeholder="如 zhangsan" size="large" />
            </el-form-item>
            <el-form-item label="称呼 / 昵称">
              <el-input v-model="registerForm.nickname" placeholder="如 张同学" size="large" />
            </el-form-item>
            <el-form-item label="密码（至少 6 位）">
              <el-input v-model="registerForm.password" type="password" show-password placeholder="请设置登录密码" size="large" />
            </el-form-item>
            <el-form-item label="目标技术方向">
              <el-select v-model="registerForm.targetRole" size="large" style="width: 100%;">
                <el-option label="Java 后端开发工程师" value="java-backend" />
                <el-option label="Web 前端开发工程师" value="web-frontend" />
                <el-option label="Python 算法工程师" value="python-algorithm" />
              </el-select>
            </el-form-item>
            <button type="submit" class="primary-btn" :disabled="loading">
              {{ loading ? '正在创建...' : '注册并开始练习' }}
            </button>
          </el-form>
        </el-tab-pane>
      </el-tabs>

      <div class="divider"><span>快捷体验</span></div>

      <button type="button" class="demo-btn" :disabled="loading" @click="handleDemoLogin">
        使用演示账号一键体验（demo / demo123）
      </button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import axios from 'axios'
import { ElMessage } from 'element-plus'
import { setAuthSession } from '../utils/auth'

const route = useRoute()
const router = useRouter()

const activeTab = ref<'login' | 'register'>('login')
const loading = ref(false)

const loginForm = reactive({ username: '', password: '' })
const registerForm = reactive({
  username: '',
  nickname: '',
  password: '',
  targetRole: 'java-backend'
})

function redirectAfterAuth() {
  const target = typeof route.query.redirect === 'string' && route.query.redirect.startsWith('/')
    ? route.query.redirect
    : '/'
  router.replace(target)
}

async function handleLogin() {
  if (!loginForm.username.trim() || !loginForm.password.trim()) {
    ElMessage.warning('请输入用户名和密码')
    return
  }
  loading.value = true
  try {
    const { data } = await axios.post('/api/auth/login', loginForm)
    setAuthSession(data.token, data.user)
    ElMessage.success(`欢迎回来，${data.user.nickname}`)
    redirectAfterAuth()
  } catch (err: any) {
    ElMessage.error(err?.response?.data?.error || '登录失败，请检查用户名与密码')
  } finally {
    loading.value = false
  }
}

async function handleRegister() {
  if (registerForm.username.trim().length < 3 || registerForm.password.trim().length < 6) {
    ElMessage.warning('用户名至少 3 位，密码至少 6 位')
    return
  }
  loading.value = true
  try {
    const { data } = await axios.post('/api/auth/register', registerForm)
    setAuthSession(data.token, data.user)
    ElMessage.success(`注册成功，欢迎 ${data.user.nickname}`)
    redirectAfterAuth()
  } catch (err: any) {
    ElMessage.error(err?.response?.data?.error || '注册失败，请重试')
  } finally {
    loading.value = false
  }
}

async function handleDemoLogin() {
  loading.value = true
  try {
    const { data } = await axios.post('/api/auth/demo')
    setAuthSession(data.token, data.user)
    ElMessage.success('已使用演示账号登录')
    redirectAfterAuth()
  } catch (err: any) {
    ElMessage.error(err?.response?.data?.error || '演示账号登录失败，请确认后端已启动')
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.auth-page {
  min-height: calc(100vh - 140px);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 20px;
}
.auth-card {
  width: 100%;
  max-width: 440px;
  background: var(--paper-pure);
  border: 1px solid var(--paper-border);
  border-top: 3px solid var(--cobalt);
  border-radius: 6px;
  padding: 32px 34px 30px;
  box-shadow: 0 8px 30px rgba(28, 25, 23, 0.05);
}
.auth-kicker {
  text-align: center;
  font-size: 11px;
  letter-spacing: 0.16em;
  color: var(--cobalt);
  font-weight: 600;
  margin-bottom: 16px;
}
.auth-brand {
  text-align: center;
  margin-bottom: 24px;
}
.auth-seal {
  width: 44px;
  height: 44px;
  margin: 0 auto 12px;
  border-radius: 4px;
  background: var(--cobalt);
  color: #F8F6F0;
  font-family: var(--font-serif);
  font-weight: 900;
  font-size: 22px;
  display: flex;
  align-items: center;
  justify-content: center;
}
.auth-brand h1 {
  font-family: var(--font-serif);
  font-weight: 900;
  margin: 0 0 8px;
  font-size: 24px;
  color: var(--ink-primary);
  letter-spacing: 0.03em;
}
.auth-brand p {
  margin: 0;
  font-size: 13px;
  color: var(--ink-secondary);
  line-height: 1.65;
}
.primary-btn {
  width: 100%;
  border: none;
  border-radius: 4px;
  padding: 12px 16px;
  font-size: 14.5px;
  font-weight: 600;
  color: #F8F6F0;
  background: var(--cobalt);
  cursor: pointer;
  margin-top: 6px;
  letter-spacing: 0.04em;
  transition: background 0.18s ease;
}
.primary-btn:hover:not(:disabled) {
  background: var(--cobalt-dark);
}
.primary-btn:disabled {
  opacity: 0.55;
  cursor: not-allowed;
}
.divider {
  display: flex;
  align-items: center;
  margin: 22px 0 14px;
  color: var(--ink-muted);
  font-size: 12px;
  letter-spacing: 0.08em;
}
.divider::before,
.divider::after {
  content: "";
  flex: 1;
  height: 1px;
  background: var(--paper-border);
}
.divider span {
  padding: 0 12px;
}
.demo-btn {
  width: 100%;
  border: 1px solid var(--cobalt-border);
  border-radius: 4px;
  padding: 11px 16px;
  font-size: 13.5px;
  font-weight: 600;
  color: var(--cobalt);
  background: var(--cobalt-soft);
  cursor: pointer;
  transition: all 0.18s ease;
}
.demo-btn:hover:not(:disabled) {
  background: rgba(29, 78, 216, 0.14);
}
</style>
