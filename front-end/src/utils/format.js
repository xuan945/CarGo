export function currency(value) {
  if (value == null) return '—'

  // ABAC 列级策略会将价格替换为 ****** 或局部遮蔽字符串，不能继续按数值格式化
  if (typeof value === 'string' && value.includes('*')) return value

  const amount = typeof value === 'number' ? value : Number(value)
  if (!Number.isFinite(amount)) return '—'

  return new Intl.NumberFormat('zh-CN', {
    style: 'currency',
    currency: 'CNY',
    maximumFractionDigits: 0,
  }).format(amount)
}

export function dateTime(value) {
  if (!value) return '—'
  return new Intl.DateTimeFormat('zh-CN', { dateStyle: 'medium', timeStyle: 'short' }).format(new Date(value))
}

export function uuid() {
  return globalThis.crypto?.randomUUID?.() || `${Date.now()}-${Math.random().toString(16).slice(2)}`
}
