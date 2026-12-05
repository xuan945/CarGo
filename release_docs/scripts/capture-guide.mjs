// Capture the existing UI using the project's Playwright dependency.
import { chromium } from '../../front-end/node_modules/playwright/index.mjs'
import { fileURLToPath } from 'node:url'

const baseURL = process.env.CARGO_GUIDE_URL || 'http://localhost:5173'
const output = fileURLToPath(new URL('../images/', import.meta.url))
const browser = await chromium.launch({ channel: 'chrome', headless: true })
const page = await browser.newPage({ baseURL, viewport: { width: 1440, height: 900 } })

async function capture(path, name, expected, extraMasks = []) {
  await page.goto(path)
  await page.getByRole('heading', { name: expected, exact: false }).first().waitFor({ timeout: 15000 })
  await page.locator('.el-loading-mask:visible').first().waitFor({ state: 'hidden', timeout: 5000 }).catch(() => {})
  // Administration screenshots show the workflow and column labels without publishing existing records.
  const mask = ['.el-table__body-wrapper tbody', '.el-tree-node__label', '.el-message', ...extraMasks].map((selector) => page.locator(selector))
  await page.screenshot({ path: `${output}${name}.png`, animations: 'disabled', mask, maskColor: '#e5e7eb' })
  console.log(name)
}

async function switchToTenant(type) {
  const user = await page.evaluate(() => JSON.parse(sessionStorage.getItem('cargo.user')))
  if (user.tenants.find((tenant) => tenant.tenantId === user.tenantId)?.tenantType === type) return
  const target = user.tenants.find((tenant) => tenant.tenantType === type)
  if (!target) throw new Error(`No tenant of type ${type}`)
  await page.getByText('当前租户', { exact: true }).locator('..').locator('.el-select__wrapper').click()
  await page.getByRole('option', { name: target.tenantName, exact: true }).click()
  await page.waitForFunction((id) => JSON.parse(sessionStorage.getItem('cargo.user')).tenantId === id, target.tenantId)
  await page.waitForURL(/\/dealer\/organizations$/)
}

try {
  await capture('/vehicles', 'portal-new', /新车/)
  await capture('/pre-owned-vehicles', 'portal-used', /二手/)
  await capture('/auctions', 'portal-auction', /匿名竞价/)
  await capture('/flash-sales', 'portal-flash', /秒杀/)
  await page.goto('/login')
  await page.getByLabel('账号', { exact: true }).fill(process.env.CARGO_GUIDE_ACCOUNT || 'admin')
  if (!process.env.CARGO_GUIDE_PASSWORD) throw new Error('Set CARGO_GUIDE_PASSWORD for authenticated screenshots')
  await page.getByLabel('密码', { exact: true }).fill(process.env.CARGO_GUIDE_PASSWORD)
  await page.getByRole('button', { name: '登录', exact: true }).click()
  await page.waitForURL(/\/dealer\//)
  const commonMasks = ['.admin-body > header .el-select__selected-item', '.el-descriptions__content', '.account-meta p', '.account-name', '.org-current', 'input', '.el-tag']
  const ordinary = [
    ['/dealer/organizations', 'organization', /组织与成员/],
    ['/dealer/permissions/roles', 'permission-roles', /角色绑定/],
    ['/dealer/permissions/rbac', 'permission-rbac', /RBAC/],
    ['/dealer/permissions/abac', 'permission-abac', /ABAC/],
    ['/dealer/permissions/sensitive-fields', 'permission-sensitive', /敏感字段/],
    ['/dealer/vehicles', 'dealer-new', /新车管理/],
    ['/dealer/pre-owned-vehicles', 'dealer-used', /二手车管理/],
    ['/dealer/leads', 'dealer-lead', /线索管理/],
    ['/dealer/auctions', 'dealer-auction', /拍卖管理/],
    ['/dealer/flash-sales', 'dealer-flash', /新车秒杀管理/],
  ]
  if (process.env.CARGO_GUIDE_PLATFORM_ONLY !== '1') {
    await switchToTenant('NORMAL')
    for (const [path, name, expected] of ordinary) {
      await capture(path, name, expected, commonMasks).catch((error) => console.error(`${name}: ${error.name}`))
    }
  }
  await switchToTenant('PLATFORM_OVERVIEW')
  const platform = [
    ['/platform/tenants', 'platform-tenants', /租户与用户/],
    ['/platform/business-modeler/platform-roles', 'modeler-roles', /平台角色/],
    ['/platform/business-modeler/actions', 'modeler-actions', /动作类型/],
    ['/platform/business-modeler/resources', 'modeler-resources', /资源类型/],
    ['/platform/business-modeler/abac-entities', 'modeler-entities', /ABAC 实体与敏感字段/],
    ['/platform/business-modeler/abac-relations', 'modeler-relations', /ABAC 父子实体/],
    ['/platform/business-modeler/abac-capabilities', 'modeler-capabilities', /ABAC 控制组件/],
  ]
  for (const [path, name, expected] of platform) {
    await capture(path, name, expected, commonMasks).catch((error) => console.error(`${name}: ${error.name}`))
  }
} finally {
  await browser.close()
}
