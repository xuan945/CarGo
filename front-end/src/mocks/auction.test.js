import { describe, expect, it } from 'vitest'

describe('auction contract mock', () => {
  it('rejects bids without an idempotency key', async () => {
    const response = await fetch('http://localhost/api/v1/auctions/301/bids', {
      method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ amount: 120000 }),
    })
    expect(response.status).toBe(422)
    expect((await response.json()).code).toBe('IDEMPOTENCY_KEY_REQUIRED')
  })

  it('accepts a valid bid and increments the authoritative version', async () => {
    const response = await fetch('http://localhost/api/v1/auctions/301/bids', {
      method: 'POST', headers: { 'Content-Type': 'application/json', 'Idempotency-Key': 'test-bid-00000001' }, body: JSON.stringify({ amount: 120000 }),
    })
    const payload = await response.json()
    expect(response.status).toBe(200)
    expect(payload.data.amount).toBe(120000)
    expect(payload.data.version).toBeGreaterThan(42)
  })
})
