import { ref, watch } from 'vue'
import { defineStore } from 'pinia'

export const useUiStore = defineStore('ui', () => {
  const dark = ref(localStorage.getItem('cargo.theme') === 'dark')
  watch(dark, (value) => { document.documentElement.classList.toggle('dark', value); localStorage.setItem('cargo.theme', value ? 'dark' : 'light') }, { immediate: true })
  return { dark }
})
