<template>
  <el-container class="app-shell">
    <el-header class="app-header">
      <div class="header-inner">
        <div class="brand" @click="router.push('/')">
          <div class="brand-mark">智</div>
          <div class="brand-copy">
            <div class="brand-title">智面 · AI 模拟面试</div>
            <div class="brand-sub">AI INTERVIEW EDITORIAL STUDIO</div>
          </div>
        </div>

        <nav class="nav-links">
          <router-link to="/" class="nav-item" :class="{ active: route.path === '/' }">首页选岗</router-link>
          <router-link to="/interview" class="nav-item" :class="{ active: route.path.startsWith('/interview') }">模拟面试间</router-link>
          <router-link :to="`/report/${latestReportId}`" class="nav-item" :class="{ active: route.path.startsWith('/report') }">评估报告</router-link>
          <router-link to="/growth" class="nav-item" :class="{ active: route.path.startsWith('/growth') }">成长曲线</router-link>
          <router-link to="/questions" class="nav-item" :class="{ active: route.path.startsWith('/questions') }">岗位题库</router-link>

          <div class="auth-area">
            <button type="button" class="server-btn" @click="openServerDialog" title="切换后端服务器地址">
              服务器
            </button>
            <template v-if="authState.user">
              <span class="user-pill">{{ authState.user.nickname }}</span>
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

    <!-- 后端服务器地址切换弹窗 -->
    <el-dialog v-model="serverDialogVisible" title="后端服务器连接设置" width="480px">
      <el-form label-position="top">
        <el-form-item label="后端 API 地址（公网服务器 http://localhost:8080，本机调试 http://localhost:8080）">
          <el-input v-model="serverUrlInput" placeholder="留空表示网页默认同源代理，桌面端建议填写完整地址" />
        </el-form-item>
        <div style="display: flex; gap: 8px; flex-wrap: wrap; margin-bottom: 12px;">
          <el-button size="small" @click="serverUrlInput = 'http://localhost:8080'">公网服务器 (localhost:8080)</el-button>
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
import { getSavedServerUrl, normalizeServerUrl, setServerUrl } from './utils/serverConfig'
import { latestReportIdRef } from './api/report'

const route = useRoute()
const router = useRouter()
const latestReportId = latestReportIdRef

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
  const target = normalizeServerUrl(serverUrlInput.value)
  if (target) {
    serverUrlInput.value = target
  }
  try {
    const { data } = await axios.get(`${target}/api/health`, { baseURL: '', timeout: 5000 })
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
:root {
  --paper-bg: #F8F6F0;
  --paper-card: #FCFBF8;
  --paper-pure: #FFFFFF;
  --paper-subtle: #F2EFE7;
  --paper-border: #E4DEC9;
  --paper-rule: #D6CFC0;
  --ink-primary: #1C1917;
  --ink-secondary: #57534E;
  --ink-muted: #8C857B;
  --cobalt: #1D4ED8;
  --cobalt-dark: #1E40AF;
  --cobalt-soft: rgba(29, 78, 216, 0.08);
  --cobalt-border: rgba(29, 78, 216, 0.28);
  --font-serif: "Source Han Serif SC", "Noto Serif SC", "Songti SC", "STSong", "SimSun", serif;
  --font-sans: "Noto Sans SC", -apple-system, BlinkMacSystemFont, "PingFang SC", "Microsoft YaHei", sans-serif;

  /* Element Plus 全局日系铜版纸 + 群青变量覆写 */
  --el-color-primary: #1D4ED8;
  --el-color-primary-light-3: #3B82F6;
  --el-color-primary-light-5: #60A5FA;
  --el-color-primary-light-7: #93C5FD;
  --el-color-primary-light-8: #BFDBFE;
  --el-color-primary-light-9: #EFF6FF;
  --el-color-primary-dark-2: #1E40AF;
  --el-bg-color: #FFFFFF;
  --el-bg-color-page: #F8F6F0;
  --el-fill-color-blank: #FFFFFF;
  --el-border-color: #E4DEC9;
  --el-border-color-light: #EAE5D9;
  --el-border-color-lighter: #F0ECE1;
  --el-text-color-primary: #1C1917;
  --el-text-color-regular: #44403C;
  --el-text-color-secondary: #78716C;
  --el-border-radius-base: 6px;
}

* {
  box-sizing: border-box;
}

html,
body,
#app {
  margin: 0;
  padding: 0;
  min-height: 100vh;
  font-family: var(--font-sans);
  color: var(--ink-primary);
  background-color: var(--paper-bg);
  -webkit-font-smoothing: antialiased;
}

.el-card {
  background: var(--paper-pure);
  border: 1px solid var(--paper-border) !important;
  border-radius: 8px !important;
}

.el-button--primary {
  background-color: var(--cobalt) !important;
  border-color: var(--cobalt) !important;
}
.el-button--primary:hover {
  background-color: var(--cobalt-dark) !important;
  border-color: var(--cobalt-dark) !important;
}
</style>

<style scoped>
.app-shell {
  min-height: 100vh;
  background-color: var(--paper-bg);
}
.app-header {
  position: sticky;
  top: 0;
  z-index: 100;
  height: 68px;
  padding: 0 28px;
  background: rgba(248, 246, 240, 0.92);
  backdrop-filter: blur(10px);
  border-bottom: 1px solid var(--paper-border);
  display: flex;
  align-items: center;
}
.header-inner {
  max-width: 1220px;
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
.brand-mark {
  width: 34px;
  height: 34px;
  border-radius: 4px;
  background: var(--cobalt);
  color: #F8F6F0;
  font-family: var(--font-serif);
  font-weight: 900;
  font-size: 18px;
  display: flex;
  align-items: center;
  justify-content: center;
}
.brand-title {
  font-family: var(--font-serif);
  font-size: 17px;
  font-weight: 900;
  color: var(--ink-primary);
  letter-spacing: 0.04em;
  line-height: 1.2;
}
.brand-sub {
  font-size: 10px;
  color: var(--ink-muted);
  letter-spacing: 0.16em;
  margin-top: 2px;
}
.nav-links {
  display: flex;
  align-items: center;
  gap: 4px;
}
.nav-item {
  text-decoration: none;
  color: var(--ink-secondary);
  font-size: 14px;
  font-weight: 500;
  padding: 7px 14px;
  border-radius: 4px;
  position: relative;
  transition: color 0.18s ease, background 0.18s ease;
}
.nav-item:hover {
  color: var(--cobalt);
  background: var(--cobalt-soft);
}
.nav-item.active {
  color: var(--cobalt);
  font-weight: 700;
  background: var(--cobalt-soft);
}
.nav-item.active::after {
  content: '';
  position: absolute;
  left: 14px;
  right: 14px;
  bottom: 2px;
  height: 2px;
  background: var(--cobalt);
}
.auth-area {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-left: 14px;
  padding-left: 14px;
  border-left: 1px solid var(--paper-rule);
}
.server-btn {
  border: 1px solid var(--paper-rule);
  background: var(--paper-pure);
  color: var(--ink-secondary);
  font-size: 12px;
  padding: 5px 11px;
  border-radius: 4px;
  cursor: pointer;
  transition: all 0.18s ease;
}
.server-btn:hover {
  color: var(--cobalt);
  border-color: var(--cobalt);
}
.user-pill {
  font-size: 13px;
  font-weight: 600;
  color: var(--ink-primary);
  padding: 4px 10px;
  background: var(--paper-subtle);
  border: 1px solid var(--paper-border);
  border-radius: 4px;
}
.logout-btn {
  border: 1px solid var(--paper-rule);
  background: transparent;
  color: var(--ink-secondary);
  font-size: 12px;
  padding: 5px 10px;
  border-radius: 4px;
  cursor: pointer;
}
.logout-btn:hover {
  color: #B91C1C;
  border-color: #FCA5A5;
  background: #FEF2F2;
}
.login-btn {
  text-decoration: none;
  font-size: 13px;
  font-weight: 600;
  color: #F8F6F0;
  background: var(--cobalt);
  padding: 6px 14px;
  border-radius: 4px;
  transition: background 0.18s ease;
}
.login-btn:hover {
  background: var(--cobalt-dark);
}
.app-main {
  max-width: 1220px;
  width: 100%;
  margin: 0 auto;
  padding: 28px 20px 56px;
}
</style>
