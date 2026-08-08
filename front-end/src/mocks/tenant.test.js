import { describe, expect, it } from 'vitest'

describe('tenant provisioning contract mock', () => {
  it('creates the tenant bootstrap resources without returning the password', async () => {
    const response = await fetch('http://localhost/api/v1/platform/tenants', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        tenantCode: `test-${Date.now()}`,
        tenantName: '测试租户',
        adminUsername: 'test.admin',
        adminPassword: 'strong-password',
      }),
    })
    const payload = await response.json()
    expect(response.status).toBe(200)
    expect(payload.data.status).toBe('ACTIVE')
    expect(payload.data.rootOrganizationId).toBeTruthy()
    expect(JSON.stringify(payload)).not.toContain('strong-password')
  })

  it('returns the backend contract conflict for a duplicate tenant code', async () => {
    const response = await fetch('http://localhost/api/v1/platform/tenants', {
      method: 'POST', headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ tenantCode: 'exists', tenantName: '已存在', adminUsername: 'test.admin', adminPassword: 'strong-password' }),
    })
    expect(response.status).toBe(409)
    expect((await response.json()).code).toBe('TENANT_CODE_EXISTS')
  })
})
