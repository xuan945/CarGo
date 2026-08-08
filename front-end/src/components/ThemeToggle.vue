<script setup>
import { Moon, Sunny } from '@element-plus/icons-vue'
import { useUiStore } from '@/stores/ui'
const ui = useUiStore()
</script>
<template>
  <el-button circle text :aria-label="ui.dark ? '切换浅色模式' : '切换深色模式'" @click="ui.dark = !ui.dark">
    <el-icon><Sunny v-if="ui.dark" /><Moon v-else /></el-icon>
  </el-button>
</template>
