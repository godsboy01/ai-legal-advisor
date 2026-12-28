<script setup lang="ts">
/** 参考依据原文抽屉：只展示标题、来源和切片正文，不负责检索。 */
import type { LawCitation } from '@/api/chat'

defineProps<{
  modelValue: boolean
  citation: LawCitation | null
}>()

const emit = defineEmits<{
  'update:modelValue': [value: boolean]
}>()
</script>

<template>
  <el-drawer
    :model-value="modelValue"
    title="引用原文"
    size="480px"
    destroy-on-close
    @update:model-value="emit('update:modelValue', $event)"
  >
    <template v-if="citation">
      <h3 class="cite-drawer-title">{{ citation.title }}</h3>
      <p class="cite-drawer-source">{{ citation.source }}</p>
      <pre class="cite-drawer-body">{{ citation.content || '暂无原文内容' }}</pre>
    </template>
  </el-drawer>
</template>

<style scoped>
.cite-drawer-title {
  margin: 0 0 8px;
  font-size: 16px;
  line-height: 1.4;
}

.cite-drawer-source {
  margin: 0 0 16px;
  color: #667085;
  font-size: 13px;
}

.cite-drawer-body {
  margin: 0;
  /* 【学习】法条原文保留换行；pre-wrap 既不丢格式，长行也能折行 */
  white-space: pre-wrap;
  word-break: break-word;
  font-family: ui-sans-serif, system-ui, sans-serif;
  font-size: 14px;
  line-height: 1.7;
  color: #1f2937;
}
</style>
