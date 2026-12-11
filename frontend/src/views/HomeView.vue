<template>
  <div>
    <el-card shadow="never" style="margin-bottom: 20px;">
      <h2 style="margin: 0 0 8px;">选择你的目标技术岗位</h2>
      <p style="margin: 0; color: #606266;">支持实时语音 / 文字双模互动、本地 RAG 考点检索与动态追问。</p>
    </el-card>
    <el-row :gutter="20">
      <el-col :span="8" v-for="role in roles" :key="role.code">
        <el-card shadow="hover">
          <h3>{{ role.name }}</h3>
          <p style="color: #606266; min-height: 44px;">{{ role.description }}</p>
          <el-button type="primary" @click="startInterview(role.code)">进入模拟面试</el-button>
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<script setup lang="ts">
import { useRouter } from 'vue-router'

const router = useRouter()
const roles = [
  { code: 'java-backend', name: 'Java 后端开发工程师', description: '聚焦并发、JVM、Spring、MySQL与高并发架构' },
  { code: 'web-frontend', name: 'Web 前端开发工程师', description: '聚焦浏览器原理、JS/TS、Vue/React、工程化与性能优化' },
  { code: 'python-algorithm', name: 'Python 算法工程师', description: '聚焦数据结构、机器学习/深度学习基础与工程落地' }
]

function startInterview(roleCode: string) {
  router.push({ path: '/interview', query: { role: roleCode } })
}
</script>
