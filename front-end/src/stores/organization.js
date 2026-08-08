import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { organizationApi } from '@/api/resources'
import { setOrganizationHeader } from '@/api/http'

export const useOrganizationStore = defineStore('organization', () => {
  const tree = ref([])
  const contexts = ref([])
  const selectedId = ref(localStorage.getItem('cargo.organizationId') || '')
  const loading = ref(false)
  const selected = computed(() => {
    const walk = (nodes) => nodes.flatMap((node) => [node, ...walk(node.children || [])])
    return walk(tree.value).find((item) => String(item.id) === String(selectedId.value))
  })
  async function load() {
    loading.value = true
    try {
      const [nextTree, nextContexts] = await Promise.all([organizationApi.tree(), organizationApi.myContexts()])
      tree.value = nextTree
      contexts.value = nextContexts
      const selectionIsValid = contexts.value.some((item) => String(item.id) === String(selectedId.value))
      if (!selectionIsValid) select(contexts.value[0]?.id || '')
    } finally {
      loading.value = false
    }
  }
  function select(id) {
    selectedId.value = id ? String(id) : ''
    if (selectedId.value) localStorage.setItem('cargo.organizationId', selectedId.value)
    else localStorage.removeItem('cargo.organizationId')
    setOrganizationHeader(selectedId.value)
  }
  setOrganizationHeader(selectedId.value)
  return { tree, contexts, selectedId, selected, loading, load, select }
})
