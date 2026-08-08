<script setup>
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { notifyError } from '@/api/http'
import { useCustomerStore } from '@/stores/customer'
const route=useRoute();const router=useRouter();const store=useCustomerStore();const registering=ref(false);const loading=ref(false);const form=reactive({username:'',mobile:'',account:'',password:''})
async function submit(){loading.value=true;try{if(registering.value)await store.register({username:form.username,mobile:form.mobile,password:form.password});else await store.login({account:form.account,password:form.password});ElMessage.success(registering.value?'注册成功':'登录成功');router.replace(route.query.redirect||'/auctions')}catch(error){notifyError(error)}finally{loading.value=false}}
</script>
<template><main class="customer-auth"><section class="surface"><h1>{{ registering?'注册买家账号':'买家登录' }}</h1><p>购买与竞拍账号独立于车商管理后台，不具有后台权限。</p><el-form label-position="top" @submit.prevent="submit"><template v-if="registering"><el-form-item label="用户名"><el-input v-model="form.username"/></el-form-item><el-form-item label="手机号"><el-input v-model="form.mobile"/></el-form-item></template><el-form-item v-else label="用户名或手机号"><el-input v-model="form.account"/></el-form-item><el-form-item label="密码"><el-input v-model="form.password" type="password" show-password/></el-form-item><el-button type="primary" native-type="submit" :loading="loading" class="submit">{{ registering?'注册并登录':'登录' }}</el-button></el-form><el-button link type="primary" @click="registering=!registering">{{ registering?'已有账号，去登录':'没有账号，立即注册' }}</el-button></section></main></template>
<style scoped>.customer-auth{display:grid;place-items:center;min-height:100vh;padding:24px;background:var(--el-fill-color-light)}.surface{width:min(420px,100%);padding:32px}.surface h1{margin-top:0}.surface p{color:var(--el-text-color-secondary);line-height:1.6}.submit{width:100%}</style>
