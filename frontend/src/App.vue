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
        </nav>
      </div>
    </el-header>

    <el-main class="app-main">
      <router-view />
    </el-main>
  </el-container>
</template>

<script setup lang="ts">
import { useRoute, useRouter } from 'vue-router'

const route = useRoute()
const router = useRouter()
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
.app-main {
  max-width: 1260px;
  width: 100%;
  margin: 0 auto;
  padding: 24px 20px 40px;
}
</style>
