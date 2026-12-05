import axios from 'axios'
import { runtimeConfig } from '@/config/runtime'
import { uuid } from '@/utils/format'

const agentHttp = axios.create({ baseURL: runtimeConfig.agentBaseUrl, timeout: 120000 })

agentHttp.interceptors.request.use((config) => {
  const token = localStorage.getItem('cargo.customerAccessToken')
  config.headers['X-Request-Id'] ||= uuid()
  if (token) config.headers.Authorization = `Bearer ${token}`
  return config
})

agentHttp.interceptors.response.use(
  (response) => response,
  (error) => {
    const normalized = new Error(
      error.response?.data?.detail || error.response?.data?.message || 'AI 助手暂时不可用，请稍后重试。',
    )
    normalized.status = error.response?.status
    normalized.requestId = error.response?.data?.requestId || error.config?.headers?.['X-Request-Id']
    return Promise.reject(normalized)
  },
)

const data = (response) => response.data

export const agentApi = {
  sessions: () => agentHttp.get('/agent/sessions').then(data),
  createSession: (title = '新对话') => agentHttp.post('/agent/sessions', { title }).then(data),
  archiveSession: (sessionId) => agentHttp.delete(`/agent/sessions/${sessionId}`),
  messages: (sessionId) => agentHttp.get(`/agent/sessions/${sessionId}/messages`).then(data),
  chat: (sessionId, message) =>
    agentHttp.post(`/agent/sessions/${sessionId}/messages`, { message }).then(data),
  confirm: (sessionId, payload) =>
    agentHttp.post(`/agent/sessions/${sessionId}/confirm`, payload).then(data),
}
