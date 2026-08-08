<script setup>
import { Files } from '@element-plus/icons-vue'
defineProps({ title: { type: String, default: '暂无数据' }, description: { type: String, default: '调整筛选条件后再试' } })
</script>
<template>
  <el-empty :description="description" :image-size="72"><template #image><el-icon :size="48"><Files /></el-icon></template><slot /></el-empty>
</template>
