<template>
  <el-card shadow="never">
    <template #header>岗位化题库浏览（队员 A 负责）</template>
    <el-alert
      title="对接 GET /api/questions?roleCode=xxx&category=xxx，支持按岗位、题型（技术/项目/场景/行为）筛选并展开查看核心考点与追问方向。"
      type="success"
      :closable="false"
    />
  </el-card>
</template>
