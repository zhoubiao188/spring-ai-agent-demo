<script setup lang="ts">
import { computed } from 'vue'
import { marked } from 'marked'
import DOMPurify from 'dompurify'
import type { ChatMessage } from '../types'

const props = defineProps<{ message: ChatMessage }>()

marked.setOptions({
  gfm: true,
  breaks: true,
})

const html = computed(() => {
  const raw = marked.parse(props.message.content || '') as string
  return DOMPurify.sanitize(raw)
})

const showThinking = computed(
  () => props.message.role === 'assistant' && !props.message.content && props.message.streaming,
)
</script>

<template>
  <article class="message" :class="[message.role, { failed: message.error }]">
    <div class="avatar">{{ message.role === 'user' ? '我' : 'AI' }}</div>
    <div class="bubble">
      <div v-if="showThinking" class="thinking" aria-label="正在思考">
        <span></span><span></span><span></span>
      </div>
      <template v-else>
        <div v-if="message.role === 'user'" class="plain-text">{{ message.content }}</div>
        <div v-else class="markdown" v-html="html"></div>
        <span v-if="message.streaming && message.content" class="stream-cursor" aria-hidden="true"></span>
      </template>
    </div>
  </article>
</template>
