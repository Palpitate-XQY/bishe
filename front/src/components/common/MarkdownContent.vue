<script setup lang="ts">
import { computed } from 'vue'
import { renderMarkdownContent } from '@/utils/markdown'

const props = withDefaults(
  defineProps<{
    markdown?: string | null
    html?: string | null
    emptyText?: string
    compact?: boolean
    framed?: boolean
  }>(),
  {
    markdown: '',
    html: '',
    emptyText: '暂无内容',
    compact: false,
    framed: true,
  },
)

const renderedHtml = computed(() => renderMarkdownContent(props.markdown, props.html))
const contentClasses = computed(() => ({
  'markdown-body--compact': props.compact,
  'markdown-body--framed': props.framed,
}))
</script>

<template>
  <article
    v-if="renderedHtml"
    class="markdown-body"
    :class="contentClasses"
    v-html="renderedHtml"
  />
  <div
    v-else
    class="markdown-body markdown-body--empty"
    :class="contentClasses"
  >
    {{ emptyText }}
  </div>
</template>
