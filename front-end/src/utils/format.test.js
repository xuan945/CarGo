import { describe, expect, it } from 'vitest'
import { currency, uuid } from './format'

describe('format utilities', () => {
  it('formats CNY without fractional noise', () => {
    expect(currency(113000)).toContain('113,000')
  })

  it('creates idempotency-safe request identifiers', () => {
    expect(uuid()).toBeTruthy()
    expect(uuid()).not.toBe(uuid())
  })
})
