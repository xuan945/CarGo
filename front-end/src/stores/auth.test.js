import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { authApi } from '@/api/auth'
import { session } from '@/api/session'
import { useAuthStore } from './auth'

describe('auth store', () => {
  beforeEach(() => {
    session.clear()
    sessionStorage.clear()
    setActivePinia(createPinia())
  })

  it('keeps access token in memory and clears the whole session on logout', async () => {
    vi.spyOn(authApi, 'login').mockResolvedValue({
      accessToken: 'access', refreshToken: 'refresh', expiresIn: 900,
      user: { id: 1, username: 'admin', tenantId: 1, status: 'ACTIVE' },
    })
    const store = useAuthStore()
    await store.login({ account: 'admin', password: 'cargo1234' })
    expect(session.getAccessToken()).toBe('access')
    expect(store.isAuthenticated).toBe(true)
    store.logout()
    expect(session.getAccessToken()).toBe('')
    expect(session.getRefreshToken()).toBe('')
  })
})
