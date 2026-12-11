<template>
  <el-card shadow="never">
    <template #header>
      <div style="display: flex; justify-content: space-between; align-items: center;">
        <span>多模态模拟面试间（当前岗位：{{ role }}）</span>
        <el-tag type="success">实时语音 + 文本双模</el-tag>
      </div>
    </template>
    <el-alert
      title="Day 3–4 队长核心开发模块：接入 Web Audio 16kHz PCM → /ws/asr → Paraformer 实时字幕 + DashScope SSE 动态追问"
      type="info"
      :closable="false"
    />
  </el-card>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'

const route = useRoute()
const role = computed(() => String(route.query.role || 'java-backend'))
</script>
