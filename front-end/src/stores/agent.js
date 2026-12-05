import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { agentApi } from '@/api/agent'

export const useAgentStore = defineStore('agent', () => {
  const open = ref(localStorage.getItem('cargo.agent.open') === 'true')
  const sessions = ref([])
  const sessionId = ref('')
  const messages = ref([])
  const loading = ref(false)
  const sending = ref(false)
  const error = ref('')

  const activeSession = computed(() => sessions.value.find((item) => item.id === sessionId.value))
  const pendingConfirmation = computed(() => {
    const last = [...messages.value].reverse().find((item) => item.role === 'assistant')
    return last?.metadata?.requiresConfirmation ? last.metadata.pendingAction : null
  })

  function toggle() {
    open.value = !open.value
    localStorage.setItem('cargo.agent.open', String(open.value))
  }

  async function initialize() {
    if (loading.value) return
    loading.value = true
    error.value = ''
    try {
      sessions.value = await agentApi.sessions()
      if (!sessions.value.length) {
        sessions.value = [await agentApi.createSession()]
      }
      const remembered = localStorage.getItem('cargo.agent.sessionId')
      const initial = sessions.value.find((item) => item.id === remembered) || sessions.value[0]
      await selectSession(initial.id)
    } catch (reason) {
      error.value = reason.message
    } finally {
      loading.value = false
    }
  }

  async function selectSession(id) {
    sessionId.value = id
    localStorage.setItem('cargo.agent.sessionId', id)
    messages.value = await agentApi.messages(id)
  }

  async function newSession() {
    const created = await agentApi.createSession()
    sessions.value.unshift(created)
    await selectSession(created.id)
  }

  async function archive(id) {
    await agentApi.archiveSession(id)
    sessions.value = sessions.value.filter((item) => item.id !== id)
    if (id === sessionId.value) {
      if (!sessions.value.length) sessions.value.push(await agentApi.createSession())
      await selectSession(sessions.value[0].id)
    }
  }

  async function send(content) {
    if (!content.trim() || sending.value) return
    sending.value = true
    error.value = ''
    const optimistic = {
      id: `local-${Date.now()}`,
      role: 'user',
      content: content.trim(),
      createdAt: new Date().toISOString(),
      metadata: {},
    }
    messages.value.push(optimistic)
    try {
      const response = await agentApi.chat(sessionId.value, content.trim())
      messages.value.push({
        id: `assistant-${response.trace_id}`,
        role: 'assistant',
        content: response.answer,
        createdAt: new Date().toISOString(),
        metadata: {
          route: response.route,
          sources: response.sources,
          requiresConfirmation: response.requires_confirmation,
          pendingAction: response.pending_action,
        },
      })
      sessions.value = await agentApi.sessions()
    } catch (reason) {
      messages.value = messages.value.filter((item) => item.id !== optimistic.id)
      error.value = reason.message
      throw reason
    } finally {
      sending.value = false
    }
  }

  async function confirm(payload) {
    if (sending.value) return
    sending.value = true
    error.value = ''
    try {
      const response = await agentApi.confirm(sessionId.value, payload)
      messages.value.push(
        {
          id: `decision-${Date.now()}`,
          role: 'user',
          content: payload.approved ? '确认提交' : '取消提交',
          createdAt: new Date().toISOString(),
          metadata: {},
        },
        {
          id: `assistant-${response.trace_id}-${Date.now()}`,
          role: 'assistant',
          content: response.answer,
          createdAt: new Date().toISOString(),
          metadata: { route: response.route, sources: response.sources },
        },
      )
    } catch (reason) {
      error.value = reason.message
      throw reason
    } finally {
      sending.value = false
    }
  }

  function reset() {
    sessions.value = []
    sessionId.value = ''
    messages.value = []
    error.value = ''
  }

  return {
    open,
    sessions,
    sessionId,
    messages,
    loading,
    sending,
    error,
    activeSession,
    pendingConfirmation,
    toggle,
    initialize,
    selectSession,
    newSession,
    archive,
    send,
    confirm,
    reset,
  }
})
