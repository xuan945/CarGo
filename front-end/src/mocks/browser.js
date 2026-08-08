import { setupWorker } from 'msw/browser'
import { runtimeConfig } from '@/config/runtime'
import { handlerGroups } from './handlers'

const enabledHandlers = [...runtimeConfig.mockDomains].flatMap((domain) => handlerGroups[domain] || [])
export const worker = setupWorker(...enabledHandlers)
