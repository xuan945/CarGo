import axios from 'axios'
import { ElMessage } from 'element-plus'
import { session } from './session'
import { runtimeConfig } from '@/config/runtime'
import { uuid } from '@/utils/format'
import { friendlyErrorMessage } from './errorMessages'

const baseURL = runtimeConfig.apiBaseUrl
export const http = axios.create({ baseURL, timeout: 36000 })
export const customerHttp = axios.create({ baseURL, timeout: 36000 })
const refreshClient = axios.create({ baseURL, timeout: 36000 })
let organizationId = localStorage.getItem('cargo.organizationId') || ''
let refreshPromise = null

export function setOrganizationHeader(id) { organizationId = id ? String(id) : '' }

http.interceptors.request.use((config) => {
  const token = session.getAccessToken()
  config.headers['X-Request-Id'] ||= uuid()
  if (token) config.headers.Authorization = `Bearer ${token}`
  if (organizationId) config.headers['X-Organization-Id'] = organizationId
  return config
})

customerHttp.interceptors.request.use((config) => {
  const token = localStorage.getItem('cargo.customerAccessToken')
  config.headers['X-Request-Id'] ||= uuid()
  if (token) config.headers.Authorization = `Bearer ${token}`
  return config
})

customerHttp.interceptors.response.use((response) => response, (error) => {
  const requestId = error.response?.data?.requestId || error.config?.headers?.['X-Request-Id']
  const code = error.response?.data?.code || error.code
  const normalized = new Error(friendlyErrorMessage({ code, status: error.response?.status, serverMessage: error.response?.data?.message, networkCode: error.code }))
  normalized.status = error.response?.status
  normalized.code = code
  normalized.requestId = requestId
  return Promise.reject(normalized)
})

async function refreshSession() {
  const refreshToken = session.getRefreshToken()
  if (!refreshToken) throw new Error('没有可用的刷新令牌')
  const { data } = await refreshClient.post('/auth/refresh', { refreshToken })
  const next = data.data || data
  session.setAccessToken(next.accessToken)
  session.setRefreshToken(next.refreshToken)
  return next.accessToken
}

http.interceptors.response.use(
  (response) => response,
  async (error) => {
    const status = error.response?.status
    const original = error.config || {}
    if (status === 401 && !original._retried && !original.url?.includes('/auth/')) {
      original._retried = true
      refreshPromise ||= refreshSession().finally(() => { refreshPromise = null })
      try {
        original.headers.Authorization = `Bearer ${await refreshPromise}`
        return http(original)
      } catch {
        session.clear()
        if (!location.pathname.startsWith('/login')) location.assign(`/login?redirect=${encodeURIComponent(location.pathname)}`)
      }
    }

    const requestId = error.response?.data?.requestId || original.headers?.['X-Request-Id']
    const code = error.response?.data?.code || error.code
    const normalized = new Error(friendlyErrorMessage({ code, status, serverMessage: error.response?.data?.message, networkCode: error.code }))
    normalized.status = status
    normalized.code = code
    normalized.requestId = requestId
    normalized.cause = error
    return Promise.reject(normalized)
  },
)

export function unwrap(response) { return response.data?.data ?? response.data }
export function notifyError(error) {
  const message = error?.message || '操作未完成，请稍后重试。'
  ElMessage.error({ message: error?.requestId ? `${message} 请求 ID：${error.requestId}` : message, duration: 6000, showClose: true })
}
