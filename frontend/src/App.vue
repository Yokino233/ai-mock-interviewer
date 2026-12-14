<template>
  <el-container class="app-shell">
    <el-header class="app-header">
      <div class="header-inner">
        <div class="brand" @click="router.push('/')">
          <div class="brand-logo">AI</div>
          <div>
            <div class="brand-title">智面 · AI 模拟面试平台</div>
            <div class="brand-sub">Multimodal Interview &amp; Capability Studio</div>
          </div>
        </div>

        <nav class="nav-links">
          <router-link to="/" class="nav-item" :class="{ active: route.path === '/' }">首页选岗</router-link>
          <router-link to="/interview" class="nav-item" :class="{ active: route.path.startsWith('/interview') }">模拟面试间</router-link>
          <router-link to="/report/demo" class="nav-item" :class="{ active: route.path.startsWith('/report') }">评估报告</router-link>
          <router-link to="/growth" class="nav-item" :class="{ active: route.path.startsWith('/growth') }">成长曲线</router-link>
          <router-link to="/questions" class="nav-item" :class="{ active: route.path.startsWith('/questions') }">岗位题库</router-link>

          <div class="auth-area">
            <button type="button" class="server-btn" @click="openServerDialog" title="切换后端服务器地址">
              ⚙ 服务器
            </button>
            <template v-if="authState.user">
              <span class="user-pill">👤 {{ authState.user.nickname }}</span>
              <button type="button" class="logout-btn" @click="handleLogout">退出</button>
            </template>
            <router-link v-else to="/login" class="login-btn">登录 / 注册</router-link>
          </div>
        </nav>
      </div>
    </el-header>

    <el-main class="app-main">
      <router-view />
    </el-main>

    <!-- 后端服务器地址切换弹窗（桌面软件支持一键切 本机 / 云端 ECS） -->
    <el-dialog v-model="serverDialogVisible" title="后端服务器连接设置" width="480px">
      <el-form label-position="top">
        <el-form-item label="后端 API 地址（如 http://localhost:8080 或 http://你的ECS_IP:8080）">
          <el-input v-model="serverUrlInput" placeholder="留空表示网页默认同源代理，桌面端建议填写完整地址" />
        </el-form-item>
        <div style="display: flex; gap: 8px; flex-wrap: wrap; margin-bottom: 12px;">
          <el-button size="small" @click="serverUrlInput = 'http://localhost:8080'">本机后端 (localhost:8080)</el-button>
          <el-button size="small" @click="testServerConnection" :loading="testingServer">测试连通性</el-button>
        </div>
        <el-alert
          v-if="serverTestMsg"
          :title="serverTestMsg"
          :type="serverTestOk ? 'success' : 'error'"
          show-icon
          :closable="false"
        />
      </el-form>
      <template #footer>
        <el-button @click="serverDialogVisible = false">取消</el-button>
        <el-button type="primary" @click="saveServerUrl">保存并生效</el-button>
      </template>
    </el-dialog>
  </el-container>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import axios from 'axios'
import { ElMessage } from 'element-plus'
import { authState, clearAuthSession } from './utils/auth'
import { getSavedServerUrl, setServerUrl } from './utils/serverConfig'

const route = useRoute()
const router = useRouter()

const serverDialogVisible = ref(false)
const serverUrlInput = ref('')
const testingServer = ref(false)
const serverTestMsg = ref('')
const serverTestOk = ref(false)

function openServerDialog() {
  serverUrlInput.value = getSavedServerUrl()
  serverTestMsg.value = ''
  serverDialogVisible.value = true
}

async function testServerConnection() {
  testingServer.value = true
  serverTestMsg.value = ''
  const target = serverUrlInput.value.trim().replace(/\/+$/, '')
  try {
    const { data } = await axios.get(`${target}/api/health`, { timeout: 5000 })
    serverTestOk.value = data?.status === 'UP'
    serverTestMsg.value = serverTestOk.value
      ? `连接成功！后端在线（大模型已配置：${data.llmConfigured ? '是' : '否'}）`
      : '后端返回状态异常'
  } catch (err: any) {
    serverTestOk.value = false
    serverTestMsg.value = '连接失败：' + (err?.message || '请检查地址或端口是否开放')
  } finally {
    testingServer.value = false
  }
}

function saveServerUrl() {
  const applied = setServerUrl(serverUrlInput.value)
  ElMessage.success(applied ? `已切换后端服务器至：${applied}` : '已恢复网页默认同源代理')
  serverDialogVisible.value = false
}

function handleLogout() {
  clearAuthSession()
  ElMessage.success('已退出登录')
  router.push('/login')
}
</script>

<style>
* {
  box-sizing: border-box;
}
html,
body,
#app {
  margin: 0;
  padding: 0;
  min-height: 100vh;
  font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", "PingFang SC", "Hiragino Sans GB", "Microsoft YaHei", sans-serif;
  color: #0f172a;
  background: radial-gradient(circle at 12% 0%, #e0e7ff 0%, #f8fafc 38%, #f1f5f9 100%);
}
</style>

<style scoped>
.app-shell {
  min-height: 100vh;
}
.app-header {
  position: sticky;
  top: 0;
  z-index: 100;
  height: 64px;
  padding: 0 24px;
  background: rgba(255, 255, 255, 0.82);
  backdrop-filter: blur(14px);
  border-bottom: 1px solid rgba(148, 163, 184, 0.22);
  display: flex;
  align-items: center;
}
.header-inner {
  max-width: 1260px;
  width: 100%;
  margin: 0 auto;
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.brand {
  display: flex;
  align-items: center;
  gap: 12px;
  cursor: pointer;
}
.brand-logo {
  width: 38px;
  height: 38px;
  border-radius: 11px;
  background: linear-gradient(135deg, #2563eb 0%, #7c3aed 100%);
  color: #ffffff;
  font-weight: 800;
  font-size: 16px;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 6px 16px rgba(37, 99, 235, 0.28);
}
.brand-title {
  font-size: 16px;
  font-weight: 700;
  color: #0f172a;
  line-height: 1.2;
}
.brand-sub {
  font-size: 11px;
  color: #64748b;
  letter-spacing: 0.3px;
}
.nav-links {
  display: flex;
  align-items: center;
  gap: 6px;
}
.nav-item {
  text-decoration: none;
  color: #475569;
  font-size: 14px;
  font-weight: 500;
  padding: 8px 14px;
  border-radius: 10px;
  transition: all 0.2s ease;
}
.nav-item:hover {
  color: #1d4ed8;
  background: rgba(37, 99, 235, 0.08);
}
.nav-item.active {
  color: #ffffff;
  background: linear-gradient(135deg, #2563eb 0%, #4f46e5 100%);
  box-shadow: 0 4px 12px rgba(37, 99, 235, 0.25);
}
.auth-area {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-left: 10px;
  padding-left: 12px;
  border-left: 1px solid #e2e8f0;
}
.user-pill {
  font-size: 13px;
  font-weight: 600;
  color: #1e293b;
  background: #f1f5f9;
  padding: 5px 11px;
  border-radius: 999px;
}
.logout-btn {
  border: 1px solid #e2e8f0;
  background: #ffffff;
  color: #64748b;
  font-size: 12px;
  padding: 5px 10px;
  border-radius: 8px;
  cursor: pointer;
}
.logout-btn:hover {
  color: #ef4444;
  border-color: #fecaca;
  background: #fef2f2;
}
.login-btn {
  text-decoration: none;
  font-size: 13px;
  font-weight: 600;
  color: #2563eb;
  background: #eff6ff;
  border: 1px solid #bfdbfe;
  padding: 6px 13px;
  border-radius: 9px;
}
.login-btn:hover {
  background: #dbeafe;
}
.server-btn {
  border: 1px solid #e2e8f0;
  background: #f8fafc;
  color: #475569;
  font-size: 12px;
  padding: 5px 10px;
  border-radius: 8px;
  cursor: pointer;
}
.server-btn:hover {
  color: #2563eb;
  border-color: #bfdbfe;
  background: #eff6ff;
}
.app-main {
  max-width: 1260px;
  width: 100%;
  margin: 0 auto;
  padding: 24px 20px 40px;
}
</style>
