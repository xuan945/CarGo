import { expect, test } from '@playwright/test'

async function signInToMock(page) {
  await page.goto('/login')
  await page.getByLabel('账号', { exact: true }).fill('admin')
  await page.getByLabel('密码', { exact: true }).fill('mock-fixture-only')
  await page.getByRole('button', { name: '登录', exact: true }).click()
}

test('public catalog loads from the contract mock', async ({ page }) => {
  await page.goto('/vehicles')
  await expect(page.getByRole('heading', { name: '找到适合你的新车' })).toBeVisible()
  await expect(page.getByText('Toyota · Camry')).toBeVisible()
})

test('lead form requires a selected vehicle before submission', async ({ page }) => {
  await page.goto('/leads/new')
  await page.getByRole('button', { name: '提交需求', exact: true }).click()
  await expect(page.getByText('请先从车辆详情页选择要咨询的车辆').first()).toBeVisible()
  await expect(page).toHaveURL(/\/leads\/new$/)
})

test('admin can sign in and reach the dealer workspace', async ({ page }) => {
  await signInToMock(page)
  await expect(page).toHaveURL(/\/dealer\/vehicles$/)
  await expect(page.getByText('正在登录并初始化…')).toBeHidden()
  await expect(page.getByRole('heading', { name: '新车管理' })).toBeVisible()
  await page.getByRole('menuitem', { name: '组织与成员' }).click()
  await expect(page).toHaveURL(/\/dealer\/organizations$/)
  await expect(page.getByRole('heading', { name: '组织与成员' })).toBeVisible()
  await page.getByRole('menuitem', { name: '权限配置器', exact: true }).click()
  await page.getByRole('menuitem', { name: '角色配置', exact: true }).click()
  await expect(page.getByRole('heading', { name: '角色配置' })).toBeVisible()
  await page.getByRole('menuitem', { name: '业务建模器', exact: true }).click()
  await page.getByRole('menuitem', { name: '平台角色', exact: true }).click()
  await expect(page.getByRole('heading', { name: '平台角色模板' })).toBeVisible()
  await page.getByRole('button', { name: '新增平台角色' }).click()
  await page.getByPlaceholder('例如 SALES_MANAGER_TEMPLATE').fill('SALES_MANAGER_TEMPLATE')
  await page.getByPlaceholder('例如 销售经理模板').fill('销售经理模板')
  await page.getByPlaceholder('平台通用角色模板').fill('平台通用角色模板')
  await page.getByRole('button', { name: '创建', exact: true }).click()
  await expect(page.getByText('SALES_MANAGER_TEMPLATE')).toBeVisible()
  await page.getByRole('menuitem', { name: 'ABAC 实体字段', exact: true }).click()
  await expect(page.getByText('历史快照 #snapshot-901')).toBeVisible()
  await expect(page.getByText('vehicle · 3 个字段')).toBeVisible()
  await page.getByRole('button', { name: '拉取最新表结构', exact: true }).first().click()
  await expect(page.getByText('已获取最新表结构')).toBeVisible()
  await expect(page.getByText(/待保存扫描 #scan-/)).toBeVisible()
  await page.getByRole('button', { name: '保存当前快照', exact: true }).click()
  await expect(page.getByText('快照已保存')).toBeVisible()
})

test('authenticated bidder receives an authoritative price update', async ({ page }) => {
  await signInToMock(page)
  await page.goto('/auctions/301')
  await page.getByRole('button', { name: '确认出价' }).click()
  await expect(page.locator('.current-price')).toContainText('114,000')
})

test('platform administrator can provision a tenant without exposing its password', async ({ page }) => {
  await signInToMock(page)
  await expect(page).toHaveURL(/\/dealer\/vehicles$/)
  await page.goto('/platform/tenants')
  const tenantCode = `tenant-${Date.now()}`
  await page.getByPlaceholder('例如 huanan-auto').fill(tenantCode)
  await page.getByPlaceholder('例如 华南汽车集团').fill('租户开通测试')
  await page.getByPlaceholder('例如 huanan.admin').fill('tenant.admin')
  await page.locator('input[type="password"]').nth(0).fill('strong-password')
  await page.locator('input[type="password"]').nth(1).fill('strong-password')
  await page.getByRole('button', { name: '开通租户', exact: true }).click()
  await page.getByRole('button', { name: '开通租户', exact: true }).last().click()
  await expect(page.getByText('租户已开通', { exact: true }).first()).toBeVisible()
  await expect(page.getByText('strong-password')).toHaveCount(0)
})
