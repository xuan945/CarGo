<script setup>
import { reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { Check } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { leadApi } from '@/api/resources'
import { notifyError } from '@/api/http'
const route = useRoute(); const sent = ref(false); const loading = ref(false); const formRef = ref()
const form = reactive({ contactName: '', mobile: '', leadType: 'INQUIRY', appointmentAt: '', vehicleId: route.query.vehicleId || '', vehicleType: route.query.vehicleType || '' })
const rules = { contactName: [{ required: true, message: '请输入姓名' }], mobile: [{ required: true, message: '请输入联系电话' }, { pattern: /^1\d{10}$/, message: '请输入 11 位手机号' }] }
async function submit() {
  if (!form.vehicleId) { ElMessage.warning('请先从车辆详情页选择要咨询的车辆'); return }
  if (form.leadType === 'TEST_DRIVE' && !form.appointmentAt) { ElMessage.warning('请选择期望到店时间'); return }
  if (!await formRef.value.validate().catch(() => false)) return
  loading.value = true
  try {
    await leadApi.create({
      vehicleId: Number(form.vehicleId),
      vehicleType: form.vehicleType,
      leadType: form.leadType,
      contactName: form.contactName,
      mobile: form.mobile,
      appointmentAt: form.leadType === 'TEST_DRIVE' ? form.appointmentAt : null,
    })
    sent.value = true
  } catch (e) { notifyError(e) } finally { loading.value = false }
}
</script>
<template><section class="page-shell lead-page"><div><p class="eyebrow">询价与预约</p><h1>告诉我们你的需求</h1><p>提交后，所属门店会安排专人联系。联系方式由服务端加密保存，并按负责人关系脱敏展示。</p><ul><li>不收取任何在线支付</li><li>预约时间以门店最终确认为准</li><li>你可以随时拒绝进一步联系</li></ul></div><div class="surface form-card"><template v-if="sent"><el-result icon="success" title="需求已提交" sub-title="门店顾问将尽快与你联系"><template #extra><RouterLink to="/vehicles"><el-button type="primary">继续看车</el-button></RouterLink></template></el-result></template><template v-else><h2>联系信息</h2><el-alert v-if="!form.vehicleId" type="warning" :closable="false" title="请先从车辆详情页选择要咨询的车辆" show-icon/><el-form ref="formRef" :model="form" :rules="rules" label-position="top"><div class="two"><el-form-item label="姓名" prop="contactName"><el-input v-model="form.contactName" /></el-form-item><el-form-item label="手机号" prop="mobile"><el-input v-model="form.mobile" maxlength="11" /></el-form-item></div><el-form-item label="需求类型"><el-radio-group v-model="form.leadType"><el-radio-button value="INQUIRY">价格询问</el-radio-button><el-radio-button value="TEST_DRIVE">预约到店</el-radio-button></el-radio-group></el-form-item><el-form-item v-if="form.leadType === 'TEST_DRIVE'" label="期望时间"><el-date-picker v-model="form.appointmentAt" type="datetime" value-format="YYYY-MM-DDTHH:mm:ssZ" /></el-form-item><el-button type="primary" size="large" :loading="loading" @click="submit">提交需求</el-button><p class="privacy"><el-icon><Check /></el-icon> 提交即表示同意门店为本次需求联系你</p></el-form></template></div></section></template>
<style scoped>.lead-page{display:grid;grid-template-columns:.8fr 1.2fr;gap:80px;padding-block:70px}.eyebrow{color:var(--el-color-primary);font-size:12px;font-weight:700}.lead-page h1{margin:8px 0;font-size:38px;letter-spacing:-.04em}.lead-page>div:first-child>p:last-of-type{color:var(--el-text-color-regular);line-height:1.8}.lead-page ul{padding:16px 0 0 20px;color:var(--el-text-color-regular);line-height:2}.form-card{padding:30px}.form-card h2{margin-top:0}.two{display:grid;grid-template-columns:1fr 1fr;gap:14px}.privacy{display:flex;align-items:center;gap:6px;color:var(--el-text-color-secondary);font-size:12px}@media(max-width:760px){.lead-page{grid-template-columns:1fr;gap:25px;padding-block:40px}.two{grid-template-columns:1fr}}</style>
