const mockDomainList = (import.meta.env.VITE_MOCK_DOMAINS || '')
  .split(',')
  .map((item) => item.trim())
  .filter(Boolean)

export const runtimeConfig = Object.freeze({
  apiBaseUrl: import.meta.env.VITE_API_BASE_URL || '/api/v1',
  agentBaseUrl: import.meta.env.VITE_AGENT_BASE_URL || '/api/v1',
  wsBaseUrl: import.meta.env.VITE_WS_BASE_URL || '/ws',
  mockDomains: new Set(mockDomainList),
})

export function isMockDomain(domain) {
  return runtimeConfig.mockDomains.has(domain)
}

export function hasMockDomains() {
  return runtimeConfig.mockDomains.size > 0
}
