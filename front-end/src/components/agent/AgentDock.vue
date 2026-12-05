<script setup>
import { computed, nextTick, onMounted, ref, watch } from 'vue'
import { ChatDotRound, Close, Delete, Plus, Promotion } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { useAgentStore } from '@/stores/agent'

const agent = useAgentStore()
const draft = ref('')
const showSessions = ref(false)
const messageList = ref(null)
const confirmation = ref({ contact_name: '', mobile: '', appointment_at: '' })

const pending = computed(() => agent.pendingConfirmation)

async function scrollToBottom() {
  await nextTick()
  if (messageList.value) messageList.value.scrollTop = messageList.value.scrollHeight
}

async function submit() {
  const content = draft.value.trim()
  if (!content) return
  draft.value = ''
  try {
    await agent.send(content)
    await scrollToBottom()
  } catch {
    draft.value = content
  }
}

async function submitConfirmation(approved) {
  if (approved && (!confirmation.value.contact_name || !confirmation.value.mobile)) {
    ElMessage.warning('请填写联系人和手机号')
    return
  }
  if (approved && pending.value?.lead_type === 'TEST_DRIVE' && !confirmation.value.appointment_at) {
    ElMessage.warning('请选择期望试驾时间')
    return
  }
  await agent.confirm({
    approved,
    contact_name: approved ? confirmation.value.contact_name : null,
    mobile: approved ? confirmation.value.mobile : null,
    appointment_at: approved && confirmation.value.appointment_at
      ? new Date(confirmation.value.appointment_at).toISOString()
      : null,
  })
  confirmation.value = { contact_name: '', mobile: '', appointment_at: '' }
  await scrollToBottom()
}

async function selectSession(id) {
  await agent.selectSession(id)
  showSessions.value = false
  await scrollToBottom()
}

function handleKeydown(event) {
  if (event.isComposing) return
  if (event.key === 'Enter' && !event.shiftKey) {
    event.preventDefault()
    submit()
  }
}

watch(() => agent.messages.length, scrollToBottom)
onMounted(agent.initialize)
</script>

<template>
  <button v-if="!agent.open" class="agent-launcher" type="button" aria-label="打开 AI 选车助手" @click="agent.toggle">
    <el-icon><ChatDotRound /></el-icon><span>AI 选车</span>
  </button>

  <aside v-else class="agent-dock" aria-label="CarGo AI 选车助手">
    <header class="agent-header">
      <div>
        <strong>CarGo AI</strong>
        <span>选车、查车、预约试驾</span>
      </div>
      <el-button circle text aria-label="关闭 AI 助手" @click="agent.toggle"><el-icon><Close /></el-icon></el-button>
    </header>

    <div class="session-bar">
      <button type="button" @click="showSessions = !showSessions">
        <span>{{ agent.activeSession?.title || '新对话' }}</span><small>{{ agent.sessions.length }} 个会话</small>
      </button>
      <el-button circle text aria-label="新建会话" @click="agent.newSession"><el-icon><Plus /></el-icon></el-button>
    </div>

    <div v-if="showSessions" class="session-menu">
      <div v-for="session in agent.sessions" :key="session.id" :class="{ active: session.id === agent.sessionId }">
        <button type="button" @click="selectSession(session.id)">{{ session.title }}</button>
        <el-button circle text aria-label="删除会话" @click.stop="agent.archive(session.id)"><el-icon><Delete /></el-icon></el-button>
      </div>
    </div>

    <div ref="messageList" class="message-list">
      <div v-if="agent.loading" class="agent-state">正在载入会话…</div>
      <div v-else-if="!agent.messages.length" class="welcome-card">
        <span>CAR EXPERT</span>
        <h3>今天想了解哪辆车？</h3>
        <p>可以查询汽车知识、本站新车/二手车/拍卖/秒杀，也能预约试驾或联系到店。</p>
        <button type="button" @click="draft = '帮我看看本站在售的新车'">看看本站新车</button>
      </div>

      <article v-for="message in agent.messages" :key="message.id" :class="['message', message.role]">
        <div class="message-role">{{ message.role === 'user' ? '我' : 'CarGo AI' }}</div>
        <div class="message-content">{{ message.content }}</div>
        <div v-if="message.metadata?.sources?.length" class="message-sources">
          <span v-for="(source, index) in message.metadata.sources.slice(0, 5)" :key="`${message.id}-${index}`">
            {{ source.title }}
          </span>
        </div>
      </article>

      <div v-if="pending" class="confirmation-card">
        <strong>提交前请确认联系信息</strong>
        <el-input v-model="confirmation.contact_name" placeholder="联系人" maxlength="100" />
        <el-input v-model="confirmation.mobile" placeholder="手机号" maxlength="24" />
        <el-date-picker
          v-if="pending.lead_type === 'TEST_DRIVE'"
          v-model="confirmation.appointment_at"
          type="datetime"
          value-format="YYYY-MM-DDTHH:mm:ss"
          placeholder="期望试驾时间"
          style="width: 100%"
        />
        <div><el-button @click="submitConfirmation(false)">取消</el-button><el-button type="primary" @click="submitConfirmation(true)">确认提交</el-button></div>
      </div>
      <div v-if="agent.sending" class="agent-state"><i></i><i></i><i></i> 正在思考</div>
      <div v-if="agent.error" class="agent-error">{{ agent.error }}</div>
    </div>

    <footer class="composer">
      <el-input
        v-model="draft"
        type="textarea"
        :rows="2"
        resize="none"
        maxlength="8000"
        placeholder="问车型、库存，或说“预约 12 号车试驾”…"
        :disabled="agent.sending || Boolean(pending)"
        @keydown="handleKeydown"
      />
      <el-button type="primary" circle :loading="agent.sending" :disabled="!draft.trim() || Boolean(pending)" @click="submit">
        <el-icon><Promotion /></el-icon>
      </el-button>
      <small>AI 可能出错；价格与库存以车辆详情页为准</small>
    </footer>
  </aside>
</template>

<style scoped>
.agent-launcher { position: fixed; right: 22px; bottom: 26px; z-index: 80; display: flex; align-items: center; gap: 8px; padding: 12px 17px; border: 0; border-radius: 999px; color: #fff; background: linear-gradient(135deg, #121b2b, #2563eb); box-shadow: 0 14px 38px rgb(20 45 90 / 28%); cursor: pointer; font-weight: 700; }
.agent-dock { position: fixed; z-index: 90; top: 72px; right: 12px; bottom: 12px; width: min(420px, calc(100vw - 24px)); display: flex; flex-direction: column; overflow: hidden; border: 1px solid rgb(148 163 184 / 24%); border-radius: 20px; background: color-mix(in srgb, var(--el-bg-color) 94%, transparent); box-shadow: 0 24px 70px rgb(15 23 42 / 24%); backdrop-filter: blur(20px); }
.agent-header { display: flex; align-items: center; justify-content: space-between; padding: 17px 18px 13px; border-bottom: 1px solid var(--el-border-color-lighter); }
.agent-header div { display: grid; gap: 2px; }.agent-header strong { font-size: 17px; }.agent-header span { color: var(--el-text-color-secondary); font-size: 12px; }
.session-bar { position: relative; display: flex; gap: 5px; padding: 8px 12px; border-bottom: 1px solid var(--el-border-color-lighter); }.session-bar > button { flex: 1; min-width: 0; display: flex; justify-content: space-between; gap: 12px; padding: 8px 10px; border: 0; border-radius: 9px; color: var(--el-text-color-primary); background: var(--el-fill-color-light); cursor: pointer; }.session-bar span { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }.session-bar small { flex: none; color: var(--el-text-color-secondary); }
.session-menu { position: absolute; z-index: 3; top: 110px; left: 12px; right: 12px; max-height: 240px; overflow: auto; padding: 6px; border: 1px solid var(--el-border-color); border-radius: 12px; background: var(--el-bg-color-overlay); box-shadow: var(--el-box-shadow-light); }.session-menu > div { display: flex; align-items: center; border-radius: 8px; }.session-menu > div.active { background: var(--el-color-primary-light-9); }.session-menu button:first-child { flex: 1; overflow: hidden; padding: 10px; border: 0; color: var(--el-text-color-primary); background: transparent; text-align: left; text-overflow: ellipsis; white-space: nowrap; cursor: pointer; }
.message-list { flex: 1; overflow-y: auto; padding: 18px 16px; background: linear-gradient(180deg, color-mix(in srgb, var(--el-color-primary) 4%, transparent), transparent 160px); }.welcome-card { padding: 22px; border: 1px solid var(--el-border-color-lighter); border-radius: 16px; background: var(--el-bg-color); }.welcome-card span { color: var(--el-color-primary); font-size: 11px; font-weight: 800; letter-spacing: .12em; }.welcome-card h3 { margin: 8px 0; font-size: 20px; }.welcome-card p { margin: 0; color: var(--el-text-color-secondary); font-size: 13px; line-height: 1.7; }.welcome-card button { margin-top: 15px; padding: 8px 11px; border: 1px solid var(--el-color-primary-light-7); border-radius: 8px; color: var(--el-color-primary); background: var(--el-color-primary-light-9); cursor: pointer; }
.message { margin-bottom: 18px; }.message.user { margin-left: 48px; }.message.assistant { margin-right: 24px; }.message-role { margin: 0 7px 5px; color: var(--el-text-color-secondary); font-size: 11px; }.user .message-role { text-align: right; }.message-content { padding: 11px 13px; border-radius: 14px; background: var(--el-fill-color-light); white-space: pre-wrap; line-height: 1.65; font-size: 14px; }.user .message-content { color: #fff; background: var(--el-color-primary); border-bottom-right-radius: 4px; }.assistant .message-content { border-bottom-left-radius: 4px; }.message-sources { display: flex; flex-wrap: wrap; gap: 5px; margin-top: 7px; }.message-sources span { padding: 3px 7px; border-radius: 999px; color: var(--el-text-color-secondary); background: var(--el-fill-color); font-size: 10px; }
.confirmation-card { display: grid; gap: 9px; margin: -4px 0 18px 0; padding: 14px; border: 1px solid var(--el-color-primary-light-7); border-radius: 14px; background: var(--el-color-primary-light-9); }.confirmation-card > div:last-child { display: flex; justify-content: flex-end; }.agent-state, .agent-error { padding: 10px; color: var(--el-text-color-secondary); text-align: center; font-size: 12px; }.agent-state i { display: inline-block; width: 4px; height: 4px; margin: 0 2px; border-radius: 50%; background: var(--el-color-primary); animation: pulse 1s infinite alternate; }.agent-state i:nth-child(2) { animation-delay: .2s; }.agent-state i:nth-child(3) { animation-delay: .4s; }.agent-error { color: var(--el-color-danger); }
.composer { position: relative; display: flex; align-items: flex-end; gap: 8px; padding: 12px 14px 27px; border-top: 1px solid var(--el-border-color-lighter); background: var(--el-bg-color); }.composer :deep(.el-textarea__inner) { padding-right: 6px; border-radius: 12px; box-shadow: none; background: var(--el-fill-color-light); }.composer small { position: absolute; left: 17px; bottom: 6px; color: var(--el-text-color-placeholder); font-size: 9px; }
@keyframes pulse { to { opacity: .25; transform: translateY(-3px); } }
@media (max-width: 680px) { .agent-dock { inset: 0; width: 100%; border: 0; border-radius: 0; }.agent-launcher { right: 14px; bottom: 16px; } }
</style>
