const fs = require('fs')
const path = require('path')

let chromium
try {
  chromium = require('playwright').chromium
} catch (error) {
  console.error('Playwright is required. Install it or set NODE_PATH to a node_modules directory containing playwright.')
  console.error(error.message)
  process.exit(1)
}

const baseUrl = process.env.FRONT_BASE_URL || 'http://127.0.0.1:5173'
const apiUrl = process.env.API_BASE_URL || 'http://127.0.0.1:8080'
const executablePath = process.env.CHROME_PATH || undefined
const headless = process.env.SMOKE_HEADLESS !== 'false'
const password = 'Admin@123456'
const demoActivityId = Number(process.env.DEMO_ACTIVITY_ID || 9001)
const suffix = Date.now().toString(36)
const repairTitle = `QA workflow repair ${suffix}`
const steps = []

const accounts = {
  admin: { username: 'admin', role: 'SUPER_ADMIN' },
  resident: { username: 'resident_demo', role: 'RESIDENT' },
  property: { username: 'property_demo', role: 'PROPERTY_ADMIN' },
  maintainer: { username: 'maintainer_demo', role: 'MAINTAINER' },
}

const T = {
  usernamePlaceholder: '\u8bf7\u8f93\u5165\u7528\u6237\u540d',
  passwordPlaceholder: '\u8bf7\u8f93\u5165\u5bc6\u7801',
  qaActivity: 'QA Demo Activity',
  signupNow: '\u7acb\u5373\u62a5\u540d',
  signed: '\u5df2\u62a5\u540d',
  cancelSignup: '\u53d6\u6d88\u62a5\u540d',
  createRepair: '\u53d1\u8d77\u62a5\u4fee',
  repairTitlePlaceholder: '\u5982\uff1a\u5ba2\u5385\u6c34\u7ba1\u6f0f\u6c34',
  repairDescPlaceholder: '\u8bf7\u8be6\u7ec6\u63cf\u8ff0\u95ee\u9898\u60c5\u51b5...',
  phonePlaceholder: '\u8bf7\u8f93\u5165\u8054\u7cfb\u7535\u8bdd',
  addressPlaceholder: '\u5982\uff1a3\u53f7\u697c 2\u5355\u5143 501\u5ba4',
  submitRepair: '\u63d0\u4ea4\u62a5\u4fee',
  adminRepair: '\u62a5\u4fee\u5de5\u5355',
  transferred: '\u5df2\u8f6c\u6d3e',
  waitConfirm: '\u5f85\u786e\u8ba4',
  done: '\u5df2\u5b8c\u6210',
  confirmSolved: '\u786e\u8ba4\u89e3\u51b3',
  evaluateService: '\u8bc4\u4ef7\u670d\u52a1',
  nextStep: '\u4e0b\u4e00\u6b65',
  submitEvaluate: '\u63d0\u4ea4\u8bc4\u4ef7',
}

function record(name, ok, detail = '') {
  steps.push({ name, ok, detail })
  console.log(`${ok ? 'PASS' : 'FAIL'} ${name}${detail ? ` - ${detail}` : ''}`)
}

function escapeRegExp(value) {
  return value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
}

function exactText(value) {
  return new RegExp(`^${escapeRegExp(value)}$`)
}

async function apiJson(pathname, options = {}, token = '') {
  const headers = {
    'Content-Type': 'application/json',
    ...(token ? { Authorization: `Bearer ${token}` } : {}),
    ...(options.headers || {}),
  }
  const res = await fetch(`${apiUrl}${pathname}`, {
    ...options,
    headers,
  })
  const text = await res.text()
  let body
  try {
    body = text ? JSON.parse(text) : null
  } catch {
    body = { raw: text }
  }
  if (!res.ok) {
    throw new Error(`${pathname} HTTP ${res.status}: ${text.slice(0, 400)}`)
  }
  return body
}

function ensureApiOk(body, action) {
  if (!body || body.code !== 0) {
    throw new Error(`${action} failed: ${JSON.stringify(body).slice(0, 700)}`)
  }
  return body.data
}

async function apiLogin(accountKey) {
  const account = accounts[accountKey]
  const loginBody = await apiJson('/api/auth/login', {
    method: 'POST',
    body: JSON.stringify({ username: account.username, password }),
  })
  const loginData = ensureApiOk(loginBody, `login ${account.username}`)
  const me = ensureApiOk(await apiJson('/api/auth/me', {}, loginData.accessToken), `load me ${account.username}`)
  if (!Array.isArray(me.roleCodes) || !me.roleCodes.includes(account.role)) {
    throw new Error(`${account.username} role mismatch: ${JSON.stringify(me.roleCodes)}`)
  }
  record('demo account login API', true, `${account.username} -> ${account.role}`)
  return { token: loginData.accessToken, me }
}

async function authed(pathname, token, options = {}, action = pathname) {
  return ensureApiOk(await apiJson(pathname, options, token), action)
}

async function clearBrowserAuth(page) {
  await page.goto(`${baseUrl}/login`, { waitUntil: 'domcontentloaded' })
  await page.evaluate(() => {
    localStorage.removeItem('access_token')
    localStorage.removeItem('smart-community:repair-create-draft')
  })
}

async function browserLogin(page, accountKey, redirect = '/') {
  const account = accounts[accountKey]
  await clearBrowserAuth(page)
  await page.goto(`${baseUrl}/login?redirect=${encodeURIComponent(redirect)}`, { waitUntil: 'networkidle' })
  await page.locator(`input[placeholder="${T.usernamePlaceholder}"]`).first().fill(account.username)
  await page.locator(`input[placeholder="${T.passwordPlaceholder}"]`).first().fill(password)
  await page
    .locator('form')
    .filter({ has: page.locator(`input[placeholder="${T.passwordPlaceholder}"]`) })
    .locator('button[type="submit"]')
    .click()
  await page.waitForURL((url) => url.pathname !== '/login', { timeout: 20000 })
  record('browser login', true, account.username)
}

async function expectVisibleText(page, text, label) {
  await page.getByText(text, { exact: false }).first().waitFor({ timeout: 20000 })
  record(label, true, text)
}

async function fillFirst(page, selector, value) {
  const locator = page.locator(selector).first()
  await locator.waitFor({ timeout: 20000 })
  await locator.fill(value)
}

function tomorrowAt(hour) {
  const date = new Date(Date.now() + 24 * 60 * 60 * 1000)
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(
    2,
    '0',
  )}T${String(hour).padStart(2, '0')}:00`
}

function pageRecords(pageData) {
  return Array.isArray(pageData && pageData.records) ? pageData.records : []
}

async function findRepairIdByTitle(token, title, apiPath) {
  const data = await authed(
    `${apiPath}?current=1&size=20&keyword=${encodeURIComponent(title)}`,
    token,
    {},
    `find repair ${title}`,
  )
  const order = pageRecords(data).find((item) => item.title === title)
  if (!order) {
    throw new Error(`repair order not found by title: ${title}`)
  }
  return order.id
}

async function confirmMessageBox(page, buttonText) {
  await page.locator('.el-message-box').last().getByRole('button', { name: exactText(buttonText) }).click()
}

async function runActivitySignupFlow(page) {
  await browserLogin(page, 'resident', `/activities/${demoActivityId}`)
  await page.goto(`${baseUrl}/activities/${demoActivityId}`, { waitUntil: 'networkidle' })
  await expectVisibleText(page, T.qaActivity, 'demo activity detail visible')

  await page.getByRole('button', { name: exactText(T.signupNow) }).click()
  await page.getByText(T.signed, { exact: false }).first().waitFor({ timeout: 20000 })
  record('resident signs up activity in browser', true, T.qaActivity)

  await page.goto(`${baseUrl}/activities/my`, { waitUntil: 'networkidle' })
  await expectVisibleText(page, T.qaActivity, 'my activities shows demo signup')
  await page.getByRole('button', { name: exactText(T.cancelSignup) }).first().click()
  await confirmMessageBox(page, T.cancelSignup)
  await page.waitForTimeout(800)
  record('resident cancels activity signup in browser', true, T.qaActivity)
}

async function createRepairInBrowser(page) {
  await browserLogin(page, 'resident', '/repair/create')
  await page.goto(`${baseUrl}/repair/create`, { waitUntil: 'networkidle' })
  await expectVisibleText(page, T.createRepair, 'repair create page visible')

  await fillFirst(page, `input[placeholder="${T.repairTitlePlaceholder}"]`, repairTitle)
  await fillFirst(
    page,
    `textarea[placeholder="${T.repairDescPlaceholder}"]`,
    'Smoke workflow: water leakage in the demo apartment needs maintenance.',
  )
  await fillFirst(page, `input[placeholder="${T.phonePlaceholder}"]`, '13900000000')
  await fillFirst(page, `input[placeholder="${T.addressPlaceholder}"]`, `Happy Garden 1-301 ${suffix}`)
  await page.locator('input[type="datetime-local"]').fill(tomorrowAt(10))
  await page.getByRole('button', { name: new RegExp(T.submitRepair) }).click()
  await page.waitForURL((url) => url.pathname === '/repair', { timeout: 25000 })
  await expectVisibleText(page, repairTitle, 'resident repair list shows created order')
  return repairTitle
}

async function verifyAdminRepairPage(page, accountKey, title, label) {
  await browserLogin(page, accountKey, '/dashboard/repair')
  await page.goto(`${baseUrl}/dashboard/repair`, { waitUntil: 'networkidle' })
  await expectVisibleText(page, T.adminRepair, `${label} repair management page visible`)
  await page.getByPlaceholder('\u5de5\u5355\u53f7/\u6807\u9898/\u63cf\u8ff0\u5173\u952e\u8bcd').fill(title)
  await page.getByRole('button', { name: /\u67e5\u8be2/ }).click()
  await expectVisibleText(page, title, `${label} can see workflow repair`)
}

async function runRepairWorkflow(page, tokens) {
  await createRepairInBrowser(page)
  const repairId = await findRepairIdByTitle(tokens.resident, repairTitle, '/api/repairs/my')
  record('created repair located by resident API', true, `id=${repairId}`)

  await verifyAdminRepairPage(page, 'property', repairTitle, 'property')

  await authed(
    `/api/repairs/${repairId}/accept`,
    tokens.property,
    { method: 'POST', body: JSON.stringify({ remark: `Smoke accept ${suffix}` }) },
    'property accepts repair',
  )
  record('property accepts repair API', true, `id=${repairId}`)

  const candidates = await authed(`/api/repairs/${repairId}/assign-candidates`, tokens.property, {}, 'assign candidates')
  const maintainer = (candidates.users || []).find((item) => item.username === accounts.maintainer.username)
  if (!maintainer) {
    throw new Error(`maintainer_demo not found in assign candidates: ${JSON.stringify(candidates).slice(0, 800)}`)
  }
  await authed(
    `/api/repairs/${repairId}/assign`,
    tokens.property,
    {
      method: 'POST',
      body: JSON.stringify({ maintainerUserId: maintainer.id, remark: `Smoke assign ${suffix}` }),
    },
    'property assigns repair',
  )
  record('property assigns repair API', true, `maintainerUserId=${maintainer.id}`)

  await page.reload({ waitUntil: 'networkidle' })
  await expectVisibleText(page, repairTitle, 'property page still shows assigned repair')

  await verifyAdminRepairPage(page, 'maintainer', repairTitle, 'maintainer')
  await authed(
    `/api/repairs/${repairId}/take`,
    tokens.maintainer,
    { method: 'POST', body: JSON.stringify({ remark: `Smoke take ${suffix}` }) },
    'maintainer takes repair',
  )
  await authed(
    `/api/repairs/${repairId}/process`,
    tokens.maintainer,
    {
      method: 'POST',
      body: JSON.stringify({ processDesc: `Smoke process note ${suffix}` }),
    },
    'maintainer processes repair',
  )
  await authed(
    `/api/repairs/${repairId}/submit`,
    tokens.maintainer,
    {
      method: 'POST',
      body: JSON.stringify({ finishDesc: `Smoke finish note ${suffix}` }),
    },
    'maintainer submits repair',
  )
  record('maintainer completes repair API steps', true, `id=${repairId}`)

  await page.reload({ waitUntil: 'networkidle' })
  await expectVisibleText(page, repairTitle, 'maintainer page shows completed submission')

  await browserLogin(page, 'resident', `/repair/${repairId}`)
  await page.goto(`${baseUrl}/repair/${repairId}`, { waitUntil: 'networkidle' })
  await expectVisibleText(page, repairTitle, 'resident repair detail visible before confirm')
  await expectVisibleText(page, T.waitConfirm, 'resident sees wait confirm status')

  await page.getByRole('button', { name: new RegExp(T.confirmSolved) }).click()
  await Promise.all([
    page.waitForResponse(
      (response) =>
        response.url().includes(`/api/repairs/${repairId}/confirm`) &&
        response.request().method() === 'POST' &&
        response.status() === 200,
      { timeout: 20000 },
    ),
    confirmMessageBox(page, T.confirmSolved),
  ])
  await page.getByText(T.done, { exact: false }).first().waitFor({ timeout: 20000 })
  record('resident confirms repair in browser', true, `id=${repairId}`)

  await page.getByRole('button', { name: new RegExp(T.evaluateService) }).click()
  await page.locator('.el-message-box').last().locator('input').fill('5')
  await confirmMessageBox(page, T.nextStep)
  await page.locator('.el-message-box').last().locator('textarea').fill(`Smoke evaluation ${suffix}`)
  await Promise.all([
    page.waitForResponse(
      (response) =>
        response.url().includes(`/api/repairs/${repairId}/evaluate`) &&
        response.request().method() === 'POST' &&
        response.status() === 200,
      { timeout: 20000 },
    ),
    confirmMessageBox(page, T.submitEvaluate),
  ])
  await page.getByText('5', { exact: false }).first().waitFor({ timeout: 20000 })
  record('resident evaluates repair in browser', true, `id=${repairId}`)

  const detail = await authed(`/api/repairs/my/${repairId}`, tokens.resident, {}, 'resident repair detail after evaluate')
  if (!['DONE', 'CLOSED'].includes(detail.status) || detail.evaluateScore !== 5) {
    throw new Error(`unexpected final repair state: ${JSON.stringify(detail).slice(0, 700)}`)
  }
  record('repair final state is evaluated', true, `${detail.status}, score=${detail.evaluateScore}`)

  const logs = await authed(`/api/repairs/${repairId}/logs`, tokens.property, {}, 'repair logs')
  const operations = new Set((logs || []).map((item) => item.operationType))
  for (const expected of ['CREATE', 'ACCEPT', 'ASSIGN', 'TAKE', 'PROCESS', 'SUBMIT', 'CONFIRM', 'EVALUATE']) {
    if (!operations.has(expected)) {
      throw new Error(`missing repair log ${expected}: ${JSON.stringify([...operations])}`)
    }
  }
  record('repair logs contain full lifecycle', true, [...operations].join(','))

  await page.goto(`${baseUrl}/dashboard`, { waitUntil: 'networkidle' })
  await page.waitForURL((url) => url.pathname === '/' || url.pathname === '/403', { timeout: 20000 })
  record('resident dashboard access remains blocked', true, page.url())
}

async function main() {
  const launchOptions = executablePath ? { headless, executablePath } : { headless }
  const browser = await chromium.launch(launchOptions)
  const page = await browser.newPage({ viewport: { width: 1366, height: 900 } })

  try {
    const tokenEntries = await Promise.all(
      Object.keys(accounts).map(async (key) => {
        const result = await apiLogin(key)
        return [key, result.token]
      }),
    )
    const tokens = Object.fromEntries(tokenEntries)

    await runActivitySignupFlow(page)
    await runRepairWorkflow(page, tokens)

    await browser.close()
    console.log(`REPAIR_WORKFLOW_SMOKE_OK repairTitle="${repairTitle}" activityId=${demoActivityId}`)
  } catch (error) {
    const repoRoot = path.resolve(__dirname, '..', '..')
    const dir = path.join(repoRoot, 'output', 'playwright')
    fs.mkdirSync(dir, { recursive: true })
    const screenshot = path.join(dir, 'repair-workflow-smoke-failure.png')
    try {
      await page.screenshot({ path: screenshot, fullPage: true })
      console.error(`Failure screenshot: ${screenshot}`)
    } catch (screenshotError) {
      console.error(`Could not capture failure screenshot: ${screenshotError.message}`)
    }
    await browser.close()
    console.error(error && error.stack ? error.stack : error)
    console.error(JSON.stringify(steps, null, 2))
    process.exit(1)
  }
}

main()
