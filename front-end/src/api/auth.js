import { http, unwrap } from './http'

export const authApi = {
  login: (payload) => http.post('/auth/login', payload).then(unwrap),
  refresh: (payload) => http.post('/auth/refresh', payload).then(unwrap),
  switchTenant: (payload) => http.post('/auth/switch-tenant', payload).then(unwrap),
}
