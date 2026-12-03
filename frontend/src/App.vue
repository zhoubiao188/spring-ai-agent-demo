<script setup lang="ts">
import { computed, nextTick, onMounted, ref, watch } from 'vue'
import MessageBubble from './components/MessageBubble.vue'
import { streamChat } from './api/chat'
import type { ChatMessage, Conversation } from './types'

const STORAGE_KEY = 'cloudship-agent-conversations-v1'

const conversations = ref<Conversation[]>([])
const activeId = ref('')
const input = ref('')
const isStreaming = ref(false)
const statusText = ref('')
const sidebarOpen = ref(false)
const chatScroll = ref<HTMLElement | null>(null)
const composer = ref<HTMLTextAreaElement | null>(null)
let controller: AbortController | null = null

const suggestions = [
  '帮我查一下订单 SO20261203001 的状态',
  '订单 SO20261202007 的物流到哪了？',
  '七天无理由退货的规则是什么？',
  '我要申请退款，订单号 SO20261203001',
]

const activeConversation = computed(() =>
  conversations.value.find((conversation) => conversation.id === activeId.value),
)

const hasMessages = computed(() => (activeConversation.value?.messages.length ?? 0) > 0)

const headerTitle = computed(() => {
  const conversation = activeConversation.value
  if (!conversation || conversation.messages.length === 0) {
    return '云舟商城 · AI 售后 Agent'
  }
  return conversation.title
})

onMounted(() => {
  try {
    const raw = localStorage.getItem(STORAGE_KEY)
    if (raw) {
      const parsed = JSON.parse(raw) as Conversation[]
      conversations.value = parsed.map((conversation) => ({
        ...conversation,
        messages: conversation.messages.map((message) => ({ ...message, streaming: false })),
      }))
    }
  } catch {
    // 本地缓存损坏时忽略，重新开始即可
  }

  if (conversations.value.length === 0) {
    createConversation()
  } else {
    activeId.value = conversations.value[0].id
  }
  nextTick(() => composer.value?.focus())
})

watch(
  conversations,
  () => {
    if (!isStreaming.value) {
      persist()
    }
  },
  { deep: true },
)

watch(
  () => {
    const messages = activeConversation.value?.messages ?? []
    return `${messages.length}:${messages[messages.length - 1]?.content.length ?? 0}`
  },
  () => nextTick(scrollToBottom),
)

watch(activeId, () => {
  sidebarOpen.value = false
  nextTick(() => composer.value?.focus())
})

function uid(): string {
  if (typeof crypto !== 'undefined' && 'randomUUID' in crypto) {
    return crypto.randomUUID()
  }
  return `${Date.now()}-${Math.random().toString(16).slice(2)}`
}

function persist() {
  try {
    const snapshot = conversations.value.map((conversation) => ({
      ...conversation,
      messages: conversation.messages.map((message) => ({ ...message, streaming: false })),
    }))
    localStorage.setItem(STORAGE_KEY, JSON.stringify(snapshot))
  } catch {
    // 隐私模式或存储已满时静默失败，不影响对话
  }
}

function createConversation() {
  stopStreaming()
  const conversation: Conversation = {
    id: uid(),
    title: '新对话',
    messages: [],
    createdAt: Date.now(),
  }
  conversations.value.unshift(conversation)
  activeId.value = conversation.id
  input.value = ''
  nextTick(() => composer.value?.focus())
}

function selectConversation(id: string) {
  activeId.value = id
}

function removeConversation(id: string) {
  if (activeId.value === id) {
    stopStreaming()
  }
  conversations.value = conversations.value.filter((conversation) => conversation.id !== id)
  if (conversations.value.length === 0) {
    createConversation()
  } else if (!conversations.value.some((conversation) => conversation.id === activeId.value)) {
    activeId.value = conversations.value[0].id
  }
  persist()
}

function stopStreaming() {
  if (controller) {
    controller.abort()
    controller = null
  }
  isStreaming.value = false
  statusText.value = ''
}

function onEnter(event: KeyboardEvent) {
  if (event.isComposing) return
  send()
}

async function send(text?: string) {
  const content = (text ?? input.value).trim()
  if (!content || isStreaming.value) return

  const conversation = activeConversation.value
  if (!conversation) return

  input.value = ''
  resetComposer()
  if (conversation.messages.length === 0) {
    conversation.title = content.length > 26 ? `${content.slice(0, 26)}…` : content
  }
  conversation.messages.push({ id: uid(), role: 'user', content })

  conversation.messages.push({
    id: uid(),
    role: 'assistant',
    content: '',
    streaming: true,
  })
  // push 之后必须从 reactive 数组里取回代理对象，
  // 直接修改 push 前的原始对象不会触发 Vue 更新。
  const assistant = conversation.messages[conversation.messages.length - 1]

  isStreaming.value = true
  statusText.value = 'Agent 正在思考…'
  controller = new AbortController()
  let gotDelta = false

  try {
    await streamChat(
      { message: content, conversationId: conversation.id },
      {
        onDelta: (delta) => {
          gotDelta = true
          statusText.value = '正在生成回复…'
          assistant.content += delta
        },
        onDone: () => {
          assistant.streaming = false
        },
        onError: (message) => {
          assistant.error = true
          assistant.content = message
        },
      },
      controller.signal,
    )
  } catch (error) {
    if ((error as Error).name === 'AbortError') {
      if (!assistant.content) {
        assistant.content = '（已停止生成）'
      }
    } else {
      assistant.error = true
      assistant.content = `请求失败：${(error as Error).message || '请检查后端服务是否启动'}`
    }
  } finally {
    assistant.streaming = false
    if (!gotDelta && !assistant.content) {
      assistant.content = '没有收到回复，请检查 `agent-service` 是否启动，或配置 `AI_API_KEY`。'
    }
    isStreaming.value = false
    statusText.value = ''
    controller = null
    persist()
  }
}

function autoResize(event: Event) {
  const element = event.target as HTMLTextAreaElement
  element.style.height = 'auto'
  element.style.height = `${Math.min(element.scrollHeight, 168)}px`
}

function resetComposer() {
  nextTick(() => {
    if (composer.value) {
      composer.value.style.height = 'auto'
      composer.value.focus()
    }
  })
}

function scrollToBottom() {
  const element = chatScroll.value
  if (element) {
    element.scrollTop = element.scrollHeight
  }
}

function formatRelative(timestamp: number): string {
  const minutes = Math.floor((Date.now() - timestamp) / 60000)
  if (minutes < 1) return '刚刚'
  if (minutes < 60) return `${minutes} 分钟前`
  const hours = Math.floor(minutes / 60)
  if (hours < 24) return `${hours} 小时前`
  return new Date(timestamp).toLocaleDateString('zh-CN', { month: '2-digit', day: '2-digit' })
}
</script>

<template>
  <div class="app-shell">
    <div v-if="sidebarOpen" class="sidebar-mask" @click="sidebarOpen = false"></div>

    <aside class="sidebar" :class="{ open: sidebarOpen }">
      <div class="brand">
        <div class="brand-mark">云</div>
        <div class="brand-text">
          <strong>CloudShip</strong>
          <span>AI 售后 Agent</span>
        </div>
      </div>

      <button class="new-chat" type="button" @click="createConversation">
        <svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" aria-hidden="true">
          <path d="M12 5v14M5 12h14" />
        </svg>
        新建对话
      </button>

      <div class="conversation-list">
        <div
          v-for="conversation in conversations"
          :key="conversation.id"
          class="conversation-item"
          :class="{ active: conversation.id === activeId }"
          role="button"
          tabindex="0"
          @click="selectConversation(conversation.id)"
          @keydown.enter="selectConversation(conversation.id)"
        >
          <span class="conversation-title">{{ conversation.title }}</span>
          <span class="conversation-time">{{ formatRelative(conversation.createdAt) }}</span>
          <button
            class="delete"
            type="button"
            aria-label="删除会话"
            @click.stop="removeConversation(conversation.id)"
          >
            ×
          </button>
        </div>
      </div>

      <div class="sidebar-footer">
        <div class="stack-badges">
          <span>Spring AI</span>
          <span>Gateway</span>
          <span>Vue 3</span>
        </div>
        <p>演示数据，仅用于技术学习</p>
      </div>
    </aside>

    <main class="main">
      <header class="topbar">
        <button class="icon-btn menu" type="button" aria-label="打开会话列表" @click="sidebarOpen = true">
          <svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" aria-hidden="true">
            <path d="M4 6h16M4 12h16M4 18h16" />
          </svg>
        </button>
        <div class="topbar-title">
          <h1>{{ headerTitle }}</h1>
          <p>
            <span class="dot" :class="{ busy: isStreaming }"></span>
            {{ statusText || '在线 · 工具调用已启用' }}
          </p>
        </div>
        <div class="model-badge">Qwen · Spring AI</div>
      </header>

      <section ref="chatScroll" class="chat-scroll">
        <div v-if="!hasMessages" class="hero">
          <div class="hero-badge">AI AGENT · TOOL CALLING · SSE</div>
          <h2>不只是聊天，<br /><span>而是真正把事办成。</span></h2>
          <p>
            查询订单、追踪物流、检索售后政策、创建退款工单。Agent 会在需要时自动调用后端工具，
            并把结果流式返回给你。
          </p>
          <div class="suggestions">
            <button
              v-for="suggestion in suggestions"
              :key="suggestion"
              type="button"
              :disabled="isStreaming"
              @click="send(suggestion)"
            >
              {{ suggestion }}
            </button>
          </div>
          <div class="hero-note">当前连接：<code>/api/chat/stream</code> · 支持多轮记忆与工具调用</div>
        </div>

        <div v-else class="message-list">
          <MessageBubble
            v-for="message in activeConversation?.messages"
            :key="message.id"
            :message="message"
          />
        </div>
      </section>

      <footer class="composer-wrap">
        <div class="composer">
          <textarea
            ref="composer"
            v-model="input"
            rows="1"
            placeholder="输入你的问题，例如：帮我查一下订单 SO20261203001…"
            @input="autoResize"
            @keydown.enter.exact.prevent="onEnter"
          ></textarea>
          <button
            v-if="isStreaming"
            class="send stop"
            type="button"
            aria-label="停止生成"
            @click="stopStreaming"
          >
            <span class="stop-square"></span>
          </button>
          <button
            v-else
            class="send"
            type="button"
            :disabled="!input.trim()"
            aria-label="发送消息"
            @click="send()"
          >
            <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
              <path d="M22 2 11 13" />
              <path d="M22 2 15 22l-4-9-9-4 20-7Z" />
            </svg>
          </button>
        </div>
        <p class="composer-hint">Enter 发送 · Shift + Enter 换行 · AI 生成内容仅供参考</p>
      </footer>
    </main>
  </div>
</template>
