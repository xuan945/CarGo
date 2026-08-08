import { describe, expect, it, vi } from 'vitest'
import { modelerApi } from './resources'
import { http } from './http'

describe('business modeler API adapter', () => {
  it('exposes the refactored platform model contract without legacy catalog snapshots', () => {
    expect(typeof modelerApi.catalog).toBe('function')
    expect(typeof modelerApi.createPlatformRole).toBe('function')
    expect(typeof modelerApi.updatePlatformRole).toBe('function')
    expect(typeof modelerApi.saveCatalog).toBe('function')
    expect(typeof modelerApi.startSchemaScan).toBe('function')
    expect(typeof modelerApi.schemaSnapshots).toBe('function')
    expect(typeof modelerApi.confirmSchemaScan).toBe('function')
  })

  it('uses a dedicated timeout for synchronous schema scans', async () => {
    const post = vi.spyOn(http, 'post').mockResolvedValue({ data: { data: { snapshotId: 'scan-1' } } })
    await modelerApi.startSchemaScan()
    expect(post).toHaveBeenCalledWith('/modeler/schema-scans', {}, { timeout: 360000 })
  })
})
