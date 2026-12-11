<template>
  <el-container style="min-height: 100vh; background: #f5f7fa;">
    <el-header style="background: #ffffff; border-bottom: 1px solid #e4e7ed; display: flex; align-items: center; justify-content: space-between; padding: 0 24px;">
      <div style="font-size: 18px; font-weight: 700; color: #303133;">
        AI 模拟面试与能力提升平台
      </div>
      <el-menu mode="horizontal" :default-active="route.path" router :ellipsis="false" style="border-bottom: none;">
        <el-menu-item index="/">首页选岗</el-menu-item>
        <el-menu-item index="/interview">模拟面试间</el-menu-item>
        <el-menu-item index="/report/demo">评估报告</el-menu-item>
        <el-menu-item index="/growth">成长曲线</el-menu-item>
        <el-menu-item index="/questions">岗位题库</el-menu-item>
      </el-menu>
    </el-header>
    <el-main style="max-width: 1200px; width: 100%; margin: 0 auto; padding: 24px;">
      <router-view />
    </el-main>
  </el-container>
</template>

<script setup lang="ts">
import { useRoute } from 'vue-router'
const route = useRoute()
</script>
