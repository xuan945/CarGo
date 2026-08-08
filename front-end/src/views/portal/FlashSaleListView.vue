<script setup>
import { onMounted,ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { flashSaleApi } from '@/api/resources'
import { notifyError } from '@/api/http'
import { useCustomerStore } from '@/stores/customer'
import { currency,dateTime,uuid } from '@/utils/format'
const router=useRouter();const customer=useCustomerStore();const items=ref([]);const loading=ref(true);const ordering=ref(null)
async function load(){try{items.value=await flashSaleApi.list()}catch(error){notifyError(error)}finally{loading.value=false}}
async function reserve(item){if(!customer.isAuthenticated)return router.push({path:'/customer-login',query:{redirect:'/flash-sales'}});ordering.value=item.id;try{const order=await flashSaleApi.reserve(item.id,uuid());ElMessage.success(`抢购成功，订单 ${order.orderNo} 正在处理`);await load()}catch(error){notifyError(error)}finally{ordering.value=null}}
onMounted(load)
</script>
<template><section class="page-shell sale-page"><div class="page-heading"><div><h1>新车限时秒杀</h1><p>固定价格、限量库存，每个购买账号限购一单。</p></div></div><div v-loading="loading" class="sale-grid"><article v-for="item in items" :key="item.id" class="surface sale-card"><el-tag type="danger" effect="dark">限时秒杀</el-tag><h2>{{ item.title }}</h2><p>新车 #{{ item.vehicleId }}</p><strong>{{ currency(item.fixedPrice) }}</strong><dl><div><dt>剩余</dt><dd>{{ item.remainingStock }} 辆</dd></div><div><dt>时间</dt><dd>{{ dateTime(item.startAt) }} 至 {{ dateTime(item.endAt) }}</dd></div></dl><el-button type="danger" size="large" :disabled="item.remainingStock<=0" :loading="ordering===item.id" @click="reserve(item)">{{ item.remainingStock>0?'立即抢购':'已售罄' }}</el-button></article><el-empty v-if="!loading&&!items.length" description="暂无秒杀活动"/></div></section></template>
<style scoped>.sale-page{padding-block:38px 64px}.sale-grid{display:grid;grid-template-columns:repeat(auto-fill,minmax(290px,1fr));gap:16px}.sale-card{padding:24px}.sale-card h2{margin-bottom:6px}.sale-card p{color:var(--el-text-color-secondary)}.sale-card strong{display:block;margin:22px 0;color:var(--el-color-danger);font-size:32px}.sale-card dl div{display:flex;justify-content:space-between;padding:8px 0;border-bottom:1px solid var(--el-border-color-lighter)}.sale-card dt{color:var(--el-text-color-secondary)}.sale-card dd{margin:0;text-align:right}.sale-card .el-button{width:100%;margin-top:20px}</style>
