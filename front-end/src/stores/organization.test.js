import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { organizationApi } from '@/api/resources'
import { useOrganizationStore } from './organization'

describe('organization store', () => {
  beforeEach(() => {
    localStorage.clear()
    setActivePinia(createPinia())
  })

  it('drops a persisted organization that is outside the current user contexts', async () => {
    localStorage.setItem('cargo.organizationId', '10')
    vi.spyOn(organizationApi, 'tree').mockResolvedValue([])
    vi.spyOn(organizationApi, 'myContexts').mockResolvedValue([])

    const store = useOrganizationStore()
    await store.load()

    expect(store.selectedId).toBe('')
    expect(localStorage.getItem('cargo.organizationId')).toBeNull()
  })

  it('falls back to the first accessible organization', async () => {
    localStorage.setItem('cargo.organizationId', '10')
    vi.spyOn(organizationApi, 'tree').mockResolvedValue([
      { id: 20, name: '总部', children: [{ id: 21, name: '门店', children: [] }] },
    ])
    vi.spyOn(organizationApi, 'myContexts').mockResolvedValue([{ id: 21, name: '门店', orgType: 'STORE' }])

    const store = useOrganizationStore()
    await store.load()

    expect(store.selectedId).toBe('21')
    expect(localStorage.getItem('cargo.organizationId')).toBe('21')
  })
})
