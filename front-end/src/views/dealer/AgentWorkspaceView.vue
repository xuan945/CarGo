<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { ChatDotRound, Cpu, Collection, Lock, Plus, Promotion, VideoPause } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { agentApi, permissionApi } from '@/api/resources'
import { notifyError } from '@/api/http'

const props = defineProps({
  mode: { type: String, default: 'workspace' },
})
const configMode = computed(() => props.mode === 'config')
const section = ref(configMode.value ? 'agents' : 'chat')
const loading = ref(false)
const sending = ref(false)
const adminAllowed = ref(false)
const executeAllowed = ref(false)
const sessions = ref([])
const sessionId = ref(null)
const messages = ref([])
const input = ref('')
const activeRun = ref(null)
const interrupt = ref(null)
const agents = ref([])
const llms = ref([])
const skills = ref([])
const safetyRules = ref([])
const documents = ref([])
const agentDialog = ref(false)
const llmDialog = ref(false)
const skillDialog = ref(false)
const safetyDialog = ref(false)
const uploadRef = ref()
const agentForm = reactive({})
const llmForm = reactive({})
const skillForm = reactive({})
const safetyForm = reactive({})
let pollTimer = null

const busy = computed(() => sending.value || activeRun.value?.status === 'RUNNING')
const sections = computed(() => [
  { code: 'chat', label: 'Agent 会话', icon: ChatDotRound, visible: !configMode.value },
  { code: 'agents', label: 'Agent 配置', icon: Cpu, visible: configMode.value },
  { code: 'llms', label: 'LLM Lite', icon: Promotion, visible: configMode.value },
  { code: 'skills', label: 'Skill 与安全', icon: Lock, visible: configMode.value },
  { code: 'knowledge', label: '汽车知识库', icon: Collection, visible: configMode.value },
].filter((item) => item.visible))

function parseJson(value, fallback = {}) {
  try { return typeof value === 'string' ? JSON.parse(value) : (value ?? fallback) }
  catch { return fallback }
}

async function initialize() {
  loading.value = true
  try {
    const [admin, execute] = await Promise.allSettled([
      permissionApi.checkCurrent('ai_agent:admin'),
      permissionApi.checkCurrent('ai_agent:execute'),
    ])
    adminAllowed.value = admin.status === 'fulfilled' && admin.value?.allowed === true
    executeAllowed.value = execute.status === 'fulfilled' && execute.value?.allowed === true
    if (configMode.value) await loadConfig()
    else await loadSessions()
  } catch (error) { notifyError(error) }
  finally { loading.value = false }
}

async function loadSessions() {
  sessions.value = await agentApi.sessions()
}

async function selectSession(value) {
  sessionId.value = value
  messages.value = (await agentApi.messages(value)).map((item) => ({
    ...item,
    metadata: parseJson(item.metadata),
  }))
  const selected = sessions.value.find((item) => item.sessionId === value)
  if (selected?.pausedRunId) activeRun.value = await agentApi.run(selected.pausedRunId)
}

function newSession() {
  sessionId.value = null
  messages.value = []
  activeRun.value = null
  interrupt.value = null
  input.value = ''
}

async function send() {
  const value = input.value.trim()
  if (!value || busy.value) return
  input.value = ''
  messages.value.push({ role: 'USER', content: value, createdAt: new Date().toISOString() })
  sending.value = true
  try {
    const run = await agentApi.chat({ session_id: sessionId.value, message: value, page_context: { path: location.pathname } })
    sessionId.value = run.session_id
    activeRun.value = run
    await loadSessions()
    startPolling(run.run_id)
  } catch (error) { notifyError(error) }
  finally { sending.value = false }
}

function startPolling(runId) {
  stopPolling()
  const poll = async () => {
    try {
      const run = await agentApi.run(runId)
      activeRun.value = run
      if (run.status === 'RUNNING') return
      stopPolling()
      if (run.status === 'INTERRUPTED') {
        interrupt.value = run.interrupt
        return
      }
      if (run.status === 'COMPLETED') {
        messages.value.push({ role: 'ASSISTANT', content: run.reply, metadata: run.artifacts, createdAt: new Date().toISOString() })
      } else if (run.status !== 'CANCELLED') {
        ElMessage.error('Agent 运行失败，请查看服务日志。')
      }
    } catch (error) { stopPolling(); notifyError(error) }
  }
  void poll()
  pollTimer = window.setInterval(poll, 1200)
}

function stopPolling() {
  if (pollTimer) window.clearInterval(pollTimer)
  pollTimer = null
}

async function cancelRun() {
  if (!activeRun.value) return
  try {
    await agentApi.cancel(activeRun.value.run_id)
    stopPolling()
    activeRun.value.status = 'PAUSED'
    ElMessage.success('Agent 运行已暂停，可从最近检查点继续。')
  } catch (error) { notifyError(error) }
}

async function decide(approved) {
  if (approved && !executeAllowed.value) {
    ElMessage.error('当前账号没有 AI Agent 执行权限。')
    return
  }
  try {
    const run = await agentApi.resume(activeRun.value.run_id, { approved })
    interrupt.value = null
    activeRun.value = run
    startPolling(run.run_id)
  } catch (error) { notifyError(error) }
}

async function resumePaused() {
  if (!activeRun.value || activeRun.value.status !== 'PAUSED') return
  try {
    const run = await agentApi.resume(activeRun.value.run_id, {})
    activeRun.value = run
    startPolling(run.run_id)
  } catch (error) { notifyError(error) }
}

async function loadConfig() {
  const results = await Promise.all([agentApi.agents(), agentApi.llms(), agentApi.skills(), agentApi.safetyRules(), agentApi.documents()])
  ;[agents.value, llms.value, skills.value, safetyRules.value, documents.value] = results
}

function editAgent(item) {
  Object.keys(agentForm).forEach((key) => delete agentForm[key])
  Object.assign(agentForm, structuredClone(item), {
    outputSchemaText: JSON.stringify(item.output_schema, null, 2),
  })
  agentDialog.value = true
}

async function saveAgent() {
  try {
    const payload = structuredClone(agentForm)
    payload.output_schema = JSON.parse(payload.outputSchemaText)
    delete payload.outputSchemaText
    await agentApi.saveAgent(payload.agent_code, payload)
    agentDialog.value = false
    agents.value = await agentApi.agents()
    ElMessage.success('Agent 配置已保存')
  } catch (error) { notifyError(error) }
}

function editLlm(item) {
  Object.keys(llmForm).forEach((key) => delete llmForm[key])
  Object.assign(llmForm, structuredClone(item))
  llmDialog.value = true
}

function editSkill(item) {
  Object.keys(skillForm).forEach((key) => delete skillForm[key])
  Object.assign(skillForm, structuredClone(item), { toolNamesText: item.tool_names.join(',') })
  skillDialog.value = true
}

async function saveSkill() {
  try {
    const payload = { ...skillForm, tool_names: skillForm.toolNamesText.split(',').map((item) => item.trim()).filter(Boolean) }
    delete payload.toolNamesText
    await agentApi.saveSkill(payload.skill_code, payload)
    skillDialog.value = false
    skills.value = await agentApi.skills()
    ElMessage.success('Skill 配置已保存')
  } catch (error) { notifyError(error) }
}

function editSafety(item) {
  Object.keys(safetyForm).forEach((key) => delete safetyForm[key])
  Object.assign(safetyForm, structuredClone(item), {
    keywordsText: item.keywords.join(','),
    comboAText: item.combo_a.join(','),
    comboBText: item.combo_b.join(','),
  })
  safetyDialog.value = true
}

async function saveSafety() {
  try {
    const list = (value) => value.split(',').map((item) => item.trim()).filter(Boolean)
    const payload = { ...safetyForm, keywords: list(safetyForm.keywordsText), combo_a: list(safetyForm.comboAText), combo_b: list(safetyForm.comboBText) }
    delete payload.keywordsText; delete payload.comboAText; delete payload.comboBText
    await agentApi.saveSafetyRule(payload.rule_code, payload)
    safetyDialog.value = false
    safetyRules.value = await agentApi.safetyRules()
    ElMessage.success('安全规则已保存')
  } catch (error) { notifyError(error) }
}

async function saveLlm() {
  try {
    await agentApi.saveLlm(llmForm.code, { ...llmForm })
    llmDialog.value = false
    llms.value = await agentApi.llms()
    ElMessage.success('LLM 配置已保存')
  } catch (error) { notifyError(error) }
}

async function uploadFile(options) {
  try {
    const result = await agentApi.uploadDocument(options.file)
    options.onSuccess(result)
    documents.value = await agentApi.documents()
    ElMessage.success(`资料已完成预处理并建立 ${result.chunk_count} 个索引分块`)
  } catch (error) { options.onError(error); notifyError(error) }
}

function roleLabel(role) { return role === 'USER' ? '你' : 'CarGo Agent' }
function formatDate(value) { return value ? new Date(value).toLocaleString('zh-CN', { hour12: false }) : '' }

onMounted(initialize)
onBeforeUnmount(stopPolling)
</script>

<template>
  <div v-loading="loading" class="agent-workspace">
    <header class="page-heading">
      <div><span class="eyebrow">LANGGRAPH · A2A · MCP</span><h1>{{ configMode ? 'AI Agent 配置中心' : 'CarGo AI Agent' }}</h1><p>{{ configMode ? '平台管理员统一维护 Agent、模型、Skill、安全规则与知识库' : '管理后台专用的权限策略工作流与汽车资料助手' }}</p></div>
      <el-tag type="success" effect="plain">{{ configMode ? '平台管理' : '中心化多 Agent' }}</el-tag>
    </header>

    <el-tabs v-model="section" class="workspace-tabs">
      <el-tab-pane v-for="item in sections" :key="item.code" :name="item.code">
        <template #label><el-icon><component :is="item.icon" /></el-icon><span>{{ item.label }}</span></template>
      </el-tab-pane>
    </el-tabs>

    <section v-if="section === 'chat'" class="chat-shell">
      <aside class="session-panel">
        <el-button type="primary" plain :icon="Plus" @click="newSession">新建会话</el-button>
        <button v-for="item in sessions" :key="item.sessionId" :class="['session-item', { active: item.sessionId === sessionId }]" @click="selectSession(item.sessionId)">
          <strong>{{ item.title }}</strong><small>{{ formatDate(item.updatedAt) }}</small>
        </button>
        <el-empty v-if="!sessions.length" :image-size="50" description="暂无历史会话" />
      </aside>
      <div class="chat-panel">
        <div class="message-list">
          <div v-if="!messages.length" class="welcome-card"><el-icon><ChatDotRound /></el-icon><h2>我能帮你做什么？</h2><p>普通问答、汽车资料检索，或发起带风险分析、影响推算、确认和自动回滚的权限策略变更。</p></div>
          <article v-for="(message, index) in messages" :key="index" :class="['message', message.role.toLowerCase()]">
            <header><strong>{{ roleLabel(message.role) }}</strong><small>{{ formatDate(message.createdAt) }}</small></header>
            <p>{{ message.content }}</p>
            <details v-if="message.metadata && Object.keys(message.metadata).length"><summary>查看运行产物</summary><pre>{{ JSON.stringify(message.metadata, null, 2) }}</pre></details>
          </article>
          <article v-if="busy" class="message assistant pending"><header><strong>CarGo Agent</strong><el-tag size="small">运行中</el-tag></header><p>正在执行安全检查、语义路由和 Agent 工作流…</p></article>
        </div>
        <div v-if="interrupt" class="approval-card">
          <div><strong>权限行为等待确认</strong><p>{{ interrupt.message }}</p></div>
          <el-collapse><el-collapse-item title="查看翻译、风险、影响、模拟与行为列表"><pre>{{ JSON.stringify(interrupt, null, 2) }}</pre></el-collapse-item></el-collapse>
          <footer><el-button @click="decide(false)">拒绝并结束</el-button><el-button type="danger" :disabled="!executeAllowed" @click="decide(true)">确认执行</el-button></footer>
        </div>
        <form class="composer" @submit.prevent="send">
          <el-input v-model="input" type="textarea" :rows="3" maxlength="20000" show-word-limit placeholder="输入问题，或描述希望调整的权限策略…" @keydown.ctrl.enter="send" />
          <div><small>Ctrl + Enter 发送 · 权限写入前必须人工确认</small><el-button v-if="busy" :icon="VideoPause" @click="cancelRun">中断</el-button><el-button v-else-if="activeRun?.status === 'PAUSED'" type="primary" @click="resumePaused">继续上次任务</el-button><el-button v-else type="primary" :icon="Promotion" native-type="submit">发送</el-button></div>
        </form>
      </div>
    </section>

    <el-table v-else-if="section === 'agents'" :data="agents" stripe>
      <el-table-column prop="name" label="预制 Agent" min-width="190"><template #default="scope"><strong>{{ scope.row.name }}</strong><small class="block-code">{{ scope.row.agent_code }}</small></template></el-table-column>
      <el-table-column prop="agent_type" label="类型" width="180" />
      <el-table-column label="LLM" min-width="160"><template #default="scope">{{ scope.row.llm_codes.join('、') }}</template></el-table-column>
      <el-table-column label="Skill" min-width="190"><template #default="scope">{{ scope.row.skill_codes.join('、') || '—' }}</template></el-table-column>
      <el-table-column label="运行时" min-width="180"><template #default="scope">{{ scope.row.runtime.timeout_seconds }}s / 重试 {{ scope.row.runtime.retries }} / 并发 {{ scope.row.runtime.max_concurrency }}</template></el-table-column>
      <el-table-column label="状态" width="90"><template #default="scope"><el-tag :type="scope.row.enabled ? 'success' : 'info'">{{ scope.row.enabled ? '启用' : '停用' }}</el-tag></template></el-table-column>
      <el-table-column label="操作" width="90"><template #default="scope"><el-button link type="primary" @click="editAgent(scope.row)">配置</el-button></template></el-table-column>
    </el-table>

    <el-table v-else-if="section === 'llms'" :data="llms" stripe>
      <el-table-column prop="code" label="绑定编码" width="130" /><el-table-column prop="model" label="模型" min-width="190" /><el-table-column prop="api_base" label="API Base" min-width="240" /><el-table-column prop="temperature" label="Temperature" width="130" /><el-table-column prop="max_tokens" label="MaxTokens" width="120" /><el-table-column prop="timeout_seconds" label="超时" width="90" /><el-table-column label="操作" width="90"><template #default="scope"><el-button link type="primary" @click="editLlm(scope.row)">配置</el-button></template></el-table-column>
    </el-table>

    <section v-else-if="section === 'skills'" class="config-grid">
      <el-card shadow="never"><template #header><strong>Skill</strong></template><el-descriptions v-for="item in skills" :key="item.skill_code" :title="item.name" :column="1" border><el-descriptions-item label="编码">{{ item.skill_code }}</el-descriptions-item><el-descriptions-item label="说明">{{ item.description }}</el-descriptions-item><el-descriptions-item label="工具">{{ item.tool_names.join('、') || '无' }}</el-descriptions-item><el-descriptions-item label="操作"><el-button link type="primary" @click="editSkill(item)">配置</el-button></el-descriptions-item></el-descriptions></el-card>
      <el-card shadow="never"><template #header><strong>安全规则</strong></template><el-table :data="safetyRules"><el-table-column prop="rule_code" label="编码" /><el-table-column prop="rule_type" label="类型" width="100" /><el-table-column prop="direction" label="方向" width="90" /><el-table-column prop="action" label="动作" width="90" /><el-table-column label="操作" width="80"><template #default="scope"><el-button link type="primary" @click="editSafety(scope.row)">配置</el-button></template></el-table-column></el-table></el-card>
    </section>

    <section v-else-if="section === 'knowledge'" class="knowledge-panel">
      <el-upload ref="uploadRef" drag :show-file-list="false" :http-request="uploadFile" accept=".txt,.md,.pdf,.docx"><el-icon class="el-icon--upload"><Collection /></el-icon><div class="el-upload__text">拖入汽车资料，或<em>点击上传</em></div><template #tip><div class="el-upload__tip">上传后一次性完成文本提取、分块、embedding 和索引，不产生分离任务。</div></template></el-upload>
      <el-table :data="documents" stripe><el-table-column prop="filename" label="文件" min-width="240" /><el-table-column prop="content_type" label="类型" /><el-table-column prop="chunk_count" label="分块" width="90" /><el-table-column prop="status" label="状态" width="100" /><el-table-column label="更新时间" min-width="180"><template #default="scope">{{ formatDate(scope.row.updated_at) }}</template></el-table-column></el-table>
    </section>

    <el-dialog v-model="agentDialog" title="配置预制 Agent" width="760px">
      <el-form label-position="top"><div class="two-columns"><el-form-item label="名称"><el-input v-model="agentForm.name" /></el-form-item><el-form-item label="运行类型"><el-select v-model="agentForm.agent_type"><el-option label="ReAct" value="REACT"/><el-option label="PlanAndExecute" value="PLAN_AND_EXECUTE"/><el-option label="Reflection" value="REFLECTION"/></el-select></el-form-item></div><el-form-item label="说明"><el-input v-model="agentForm.description" /></el-form-item><div class="two-columns"><el-form-item label="LLM 故障转移顺序"><el-select v-model="agentForm.llm_codes" multiple><el-option v-for="item in llms" :key="item.code" :label="`${item.code} · ${item.model}`" :value="item.code"/></el-select></el-form-item><el-form-item label="绑定 Skill"><el-select v-model="agentForm.skill_codes" multiple><el-option v-for="item in skills" :key="item.skill_code" :label="item.name" :value="item.skill_code"/></el-select></el-form-item></div><el-form-item label="Prompt"><el-input v-model="agentForm.prompt_template" type="textarea" :rows="7" /></el-form-item><div class="three-columns"><el-form-item label="工作流超时（秒）"><el-input-number v-model="agentForm.runtime.timeout_seconds" :min="1" :max="3600" /></el-form-item><el-form-item label="重试次数"><el-input-number v-model="agentForm.runtime.retries" :min="0" :max="10" /></el-form-item><el-form-item label="最大并发"><el-input-number v-model="agentForm.runtime.max_concurrency" :min="1" :max="32" /></el-form-item></div><div class="three-columns"><el-form-item label="Temperature 覆盖"><el-input-number v-model="agentForm.llm_options.temperature" :min="0" :max="2" :step="0.1" /></el-form-item><el-form-item label="MaxTokens 覆盖"><el-input-number v-model="agentForm.llm_options.max_tokens" :min="64" :max="32768" /></el-form-item><el-form-item label="单次调用超时覆盖"><el-input-number v-model="agentForm.llm_options.timeout_seconds" :min="1" :max="600" /></el-form-item></div><el-form-item label="兜底回复"><el-input v-model="agentForm.runtime.fallback_reply" /></el-form-item><el-form-item label="输出 JSON Schema"><el-input v-model="agentForm.outputSchemaText" type="textarea" :rows="7" /></el-form-item><el-form-item label="状态"><el-switch v-model="agentForm.enabled" /></el-form-item></el-form>
      <template #footer><el-button @click="agentDialog = false">取消</el-button><el-button type="primary" @click="saveAgent">保存</el-button></template>
    </el-dialog>

    <el-dialog v-model="llmDialog" title="配置 LLM Lite 绑定" width="620px">
      <el-form label-position="top"><el-form-item label="模型"><el-input v-model="llmForm.model" /></el-form-item><el-form-item label="API Base"><el-input v-model="llmForm.api_base" /></el-form-item><el-form-item label="API Key 环境变量名"><el-input v-model="llmForm.api_key_env" placeholder="不在数据库保存密钥明文" /></el-form-item><div class="three-columns"><el-form-item label="Temperature"><el-input-number v-model="llmForm.temperature" :min="0" :max="2" :step="0.1" /></el-form-item><el-form-item label="MaxTokens"><el-input-number v-model="llmForm.max_tokens" :min="64" :max="32768" /></el-form-item><el-form-item label="超时（秒）"><el-input-number v-model="llmForm.timeout_seconds" :min="1" :max="600" /></el-form-item></div></el-form>
      <template #footer><el-button @click="llmDialog = false">取消</el-button><el-button type="primary" @click="saveLlm">保存</el-button></template>
    </el-dialog>

    <el-dialog v-model="skillDialog" title="配置 Skill" width="640px"><el-form label-position="top"><el-form-item label="名称"><el-input v-model="skillForm.name" /></el-form-item><el-form-item label="说明"><el-input v-model="skillForm.description" /></el-form-item><el-form-item label="Skill 指令"><el-input v-model="skillForm.instruction_text" type="textarea" :rows="6" /></el-form-item><el-form-item label="工具名（逗号分隔）"><el-input v-model="skillForm.toolNamesText" /></el-form-item><el-form-item label="启用"><el-switch v-model="skillForm.enabled" /></el-form-item></el-form><template #footer><el-button @click="skillDialog = false">取消</el-button><el-button type="primary" @click="saveSkill">保存</el-button></template></el-dialog>

    <el-dialog v-model="safetyDialog" title="配置安全规则" width="680px"><el-form label-position="top"><div class="three-columns"><el-form-item label="类型"><el-select v-model="safetyForm.rule_type"><el-option label="Keyword" value="KEYWORD"/><el-option label="Combo" value="COMBO"/><el-option label="Regex" value="REGEX"/></el-select></el-form-item><el-form-item label="方向"><el-select v-model="safetyForm.direction"><el-option label="输入" value="INPUT"/><el-option label="输出" value="OUTPUT"/><el-option label="输入输出" value="BOTH"/></el-select></el-form-item><el-form-item label="动作"><el-select v-model="safetyForm.action"><el-option label="阻断" value="BLOCK"/><el-option label="警告" value="WARN"/></el-select></el-form-item></div><el-form-item label="Regex"><el-input v-model="safetyForm.pattern" /></el-form-item><el-form-item label="Keyword（逗号分隔）"><el-input v-model="safetyForm.keywordsText" /></el-form-item><div class="two-columns"><el-form-item label="Combo A"><el-input v-model="safetyForm.comboAText" /></el-form-item><el-form-item label="Combo B"><el-input v-model="safetyForm.comboBText" /></el-form-item></div><el-form-item label="启用"><el-switch v-model="safetyForm.enabled" /></el-form-item></el-form><template #footer><el-button @click="safetyDialog = false">取消</el-button><el-button type="primary" @click="saveSafety">保存</el-button></template></el-dialog>
  </div>
</template>

<style scoped>
.agent-workspace{min-height:calc(100vh - 120px)}.page-heading{display:flex;align-items:flex-start;justify-content:space-between;margin-bottom:18px}.page-heading h1{margin:3px 0 5px;font-size:26px}.page-heading p{margin:0;color:var(--el-text-color-secondary)}.eyebrow{color:var(--el-color-primary);font-size:11px;font-weight:700;letter-spacing:.15em}.workspace-tabs :deep(.el-tabs__item){display:inline-flex;align-items:center;gap:6px}.chat-shell{display:grid;grid-template-columns:230px minmax(0,1fr);height:calc(100vh - 218px);min-height:580px;overflow:hidden;border:1px solid var(--el-border-color-light);border-radius:12px;background:var(--cargo-surface)}.session-panel{display:flex;flex-direction:column;gap:6px;padding:14px;border-right:1px solid var(--el-border-color-light);overflow:auto}.session-item{display:flex;flex-direction:column;gap:4px;width:100%;padding:10px;border:0;border-radius:8px;background:transparent;color:var(--el-text-color-primary);text-align:left;cursor:pointer}.session-item:hover,.session-item.active{background:var(--el-fill-color-light)}.session-item strong{overflow:hidden;text-overflow:ellipsis;white-space:nowrap}.session-item small{color:var(--el-text-color-secondary)}.chat-panel{display:grid;grid-template-rows:minmax(0,1fr) auto auto;min-width:0}.message-list{overflow:auto;padding:24px}.welcome-card{max-width:600px;margin:90px auto;text-align:center}.welcome-card>.el-icon{font-size:42px;color:var(--el-color-primary)}.welcome-card p{color:var(--el-text-color-secondary);line-height:1.7}.message{max-width:78%;margin-bottom:18px;padding:13px 15px;border-radius:12px;background:var(--el-fill-color-light)}.message.user{margin-left:auto;background:var(--el-color-primary-light-8)}.message header{display:flex;align-items:center;gap:10px;margin-bottom:7px}.message header small{color:var(--el-text-color-secondary)}.message p{margin:0;white-space:pre-wrap;line-height:1.65}.message details{margin-top:10px}.message pre,.approval-card pre{max-height:340px;overflow:auto;padding:10px;border-radius:6px;background:#101722;color:#dce8f8;font-size:11px;white-space:pre-wrap}.pending{opacity:.8}.composer{padding:15px;border-top:1px solid var(--el-border-color-light)}.composer>div{display:flex;align-items:center;justify-content:space-between;margin-top:8px}.composer small{color:var(--el-text-color-secondary)}.approval-card{margin:0 16px 10px;padding:14px;border:1px solid var(--el-color-danger-light-5);border-radius:10px;background:var(--el-color-danger-light-9)}.approval-card p{margin:4px 0;color:var(--el-text-color-secondary)}.approval-card footer{display:flex;justify-content:flex-end;gap:8px}.block-code{display:block;margin-top:3px;color:var(--el-text-color-secondary);font-family:monospace}.config-grid{display:grid;grid-template-columns:1fr 1fr;gap:16px}.config-grid .el-descriptions{margin-bottom:16px}.knowledge-panel{display:grid;gap:18px}.two-columns,.three-columns{display:grid;gap:14px}.two-columns{grid-template-columns:1fr 1fr}.three-columns{grid-template-columns:repeat(3,1fr)}@media(max-width:900px){.chat-shell{grid-template-columns:1fr;height:auto}.session-panel{max-height:180px;border-right:0;border-bottom:1px solid var(--el-border-color-light)}.chat-panel{min-height:600px}.config-grid{grid-template-columns:1fr}.message{max-width:92%}}
</style>
