import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { customerAuthApi } from '@/api/resources'

export const useCustomerStore = defineStore('customer', () => {
  const customer = ref(JSON.parse(localStorage.getItem('cargo.customer') || 'null'))
  const isAuthenticated = computed(() => Boolean(customer.value && localStorage.getItem('cargo.customerAccessToken')))
  function save(session) { customer.value = { customerId: session.customerId, username: session.username }; localStorage.setItem('cargo.customer', JSON.stringify(customer.value)); localStorage.setItem('cargo.customerAccessToken', session.accessToken) }
  async function login(payload) { const result = await customerAuthApi.login(payload); save(result) }
  async function register(payload) { const result = await customerAuthApi.register(payload); save(result) }
  function logout() { customer.value = null; localStorage.removeItem('cargo.customer'); localStorage.removeItem('cargo.customerAccessToken') }
  return { customer, isAuthenticated, login, register, logout }
})
