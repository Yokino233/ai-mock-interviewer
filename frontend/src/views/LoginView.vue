<template>
  <div class="auth-page">
    <div class="auth-card">
      <div class="auth-brand">
        <div class="auth-logo">AI</div>
        <h1>智面 · AI 模拟面试平台</h1>
        <p>登录账号以保存你的多模态模拟面试记录、五维评估报告与个人成长曲线</p>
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
              {{ loading ? '登录中...' : '立即登录' }}
            </button>
          </el-form>
        </el-tab-pane>

        <el-tab-pane label="注册新账号" name="register">
          <el-form label-position="top" @submit.prevent="handleRegister">
            <el-form-item label="用户名（3–32位）">
              <el-input v-model="registerForm.username" placeholder="如 zhangsan" size="large" />
            </el-form-item>
            <el-form-item label="昵称">
              <el-input v-model="registerForm.nickname" placeholder="如 张同学" size="large" />
            </el-form-item>
            <el-form-item label="密码（至少6位）">
              <el-input v-model="registerForm.password" type="password" show-password placeholder="请设置登录密码" size="large" />
            </el-form-item>
            <el-form-item label="意向技术岗位">
              <el-select v-model="registerForm.targetRole" size="large" style="width: 100%;">
                <el-option label="Java 后端开发工程师" value="java-backend" />
                <el-option label="Web 前端开发工程师" value="web-frontend" />
                <el-option label="Python 算法工程师" value="python-algorithm" />
              </el-select>
            </el-form-item>
            <button type="submit" class="primary-btn" :disabled="loading">
              {{ loading ? '注册中...' : '注册并进入系统' }}
            </button>
          </el-form>
        </el-tab-pane>
      </el-tabs>

      <div class="divider"><span>或快速体验</span></div>

      <button type="button" class="demo-btn" :disabled="loading" @click="handleDemoLogin">
        ✨ 演示账号一键登录（demo / demo123）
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

const loginForm = reactive({
  username: '',
  password: ''
})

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
    ElMessage.success(`欢迎回来，${data.user.nickname}！`)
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
    ElMessage.success(`注册成功，欢迎 ${data.user.nickname}！`)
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
    ElMessage.success('已使用演示账号登录，祝你面试顺利！')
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
  min-height: calc(100vh - 130px);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 20px;
}
.auth-card {
  width: 100%;
  max-width: 440px;
  background: #ffffff;
  border-radius: 22px;
  padding: 34px 32px 28px;
  border: 1px solid #e2e8f0;
  box-shadow: 0 20px 50px rgba(15, 23, 42, 0.09);
}
.auth-brand {
  text-align: center;
  margin-bottom: 22px;
}
.auth-logo {
  width: 52px;
  height: 52px;
  margin: 0 auto 12px;
  border-radius: 15px;
  background: linear-gradient(135deg, #2563eb 0%, #7c3aed 100%);
  color: #ffffff;
  font-size: 20px;
  font-weight: 800;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 10px 22px rgba(37, 99, 235, 0.28);
}
.auth-brand h1 {
  margin: 0 0 6px;
  font-size: 21px;
  font-weight: 800;
  color: #0f172a;
}
.auth-brand p {
  margin: 0;
  font-size: 13px;
  color: #64748b;
  line-height: 1.5;
}
.primary-btn {
  width: 100%;
  border: none;
  border-radius: 12px;
  padding: 12px 16px;
  font-size: 15px;
  font-weight: 700;
  color: #ffffff;
  background: linear-gradient(135deg, #2563eb 0%, #4f46e5 100%);
  box-shadow: 0 8px 20px rgba(37, 99, 235, 0.28);
  cursor: pointer;
  margin-top: 6px;
  transition: all 0.2s ease;
}
.primary-btn:hover:not(:disabled) {
  transform: translateY(-1px);
  box-shadow: 0 12px 24px rgba(37, 99, 235, 0.36);
}
.primary-btn:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}
.divider {
  display: flex;
  align-items: center;
  margin: 20px 0 14px;
  color: #94a3b8;
  font-size: 12px;
}
.divider::before,
.divider::after {
  content: "";
  flex: 1;
  height: 1px;
  background: #e2e8f0;
}
.divider span {
  padding: 0 12px;
}
.demo-btn {
  width: 100%;
  border: 1px solid #c7d2fe;
  border-radius: 12px;
  padding: 11px 16px;
  font-size: 13.5px;
  font-weight: 600;
  color: #4338ca;
  background: #eef2ff;
  cursor: pointer;
  transition: all 0.2s ease;
}
.demo-btn:hover:not(:disabled) {
  background: #e0e7ff;
}
</style>
