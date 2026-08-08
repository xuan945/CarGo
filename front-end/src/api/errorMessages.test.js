import { describe, expect, it } from 'vitest'
import { friendlyErrorMessage } from './errorMessages'

describe('friendlyErrorMessage', () => {
  it('uses actionable text for known business errors', () => {
    expect(friendlyErrorMessage({ code: 'ROLE_STILL_ASSIGNED', status: 409 })).toBe('该角色仍分配给部分成员，请先解除绑定。')
  })

  it('does not expose technical service messages', () => {
    expect(friendlyErrorMessage({ status: 503, serverMessage: '权限中心不可用，拒绝写操作' })).toBe('服务暂时不可用，请稍后重试。')
  })

  it('keeps safe validation details from the server', () => {
    expect(friendlyErrorMessage({ status: 400, serverMessage: '组织名称不能为空' })).toBe('组织名称不能为空')
  })

  it('keeps the credential error on the login request', () => {
    expect(friendlyErrorMessage({ code: 'UNAUTHENTICATED', status: 401, serverMessage: '账号或密码错误' })).toBe('账号或密码错误')
  })

  it('explains network failures in plain language', () => {
    expect(friendlyErrorMessage({ networkCode: 'ERR_NETWORK' })).toBe('无法连接到服务，请检查网络后重试。')
  })
})
