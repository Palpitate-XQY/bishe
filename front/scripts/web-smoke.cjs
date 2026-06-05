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
const suffix = Date.now().toString(36)
const username = `qa_web_${suffix}`
const password = 'Resident@123'
const phone = `139${String(Date.now()).slice(-8)}`
const repairTitle = `QA repair draft ${suffix}`
const steps = []

const T = {
  reset: '\u627e\u56de',
  captcha: '\u83b7\u53d6\u9a8c\u8bc1\u7801',
  usernamePlaceholder: '\u8bf7\u8f93\u5165\u7528\u6237\u540d',
  passwordPlaceholder: '\u8bf7\u8f93\u5165\u5bc6\u7801',
  welcome: '\u6b22\u8fce\u56de\u5230',
  noticeList: '\u793e\u533a\u516c\u544a',
  activityList: '\u793e\u533a\u6d3b\u52a8',
  my: '\u6211\u7684',
  createRepair: '\u53d1\u8d77\u62a5\u4fee',
  repairTitlePlaceholder: '\u5982\uff1a\u5ba2\u5385\u6c34\u7ba1\u6f0f\u6c34',
  repairDescPlaceholder: '\u8bf7\u8be6\u7ec6\u63cf\u8ff0\u95ee\u9898\u60c5\u51b5...',
  phonePlaceholder: '\u8bf7\u8f93\u5165\u8054\u7cfb\u7535\u8bdd',
  addressPlaceholder: '\u5982\uff1a3\u53f7\u697c 2\u5355\u5143 501\u5ba4',
  submitRepair: '\u63d0\u4ea4\u62a5\u4fee',
}

function record(name, ok, detail = '') {
  steps.push({ name, ok, detail })
  console.log(`${ok ? 'PASS' : 'FAIL'} ${name}${detail ? ` - ${detail}` : ''}`)
}

async function apiJson(pathname, options = {}) {
  const res = await fetch(`${apiUrl}${pathname}`, {
    ...options,
    headers: {
      'Content-Type': 'application/json',
      ...(options.headers || {}),
    },
  })
  const text = await res.text()
  let body
  try {
    body = text ? JSON.parse(text) : null
  } catch {
    body = { raw: text }
  }
  if (!res.ok) {
    throw new Error(`${pathname} HTTP ${res.status}: ${text.slice(0, 300)}`)
  }
  return body
}

function ensureApiOk(body, action) {
  if (!body || body.code !== 0) {
    throw new Error(`${action} failed: ${JSON.stringify(body).slice(0, 500)}`)
  }
  return body.data
}

async function expectUrl(page, predicate, label) {
  await page.waitForURL(predicate, { timeout: 15000 })
  record(label, true, page.url())
}

async function expectVisibleText(page, text, label) {
  await page.getByText(text, { exact: false }).first().waitFor({ timeout: 15000 })
  record(label, true, text)
}

async function fillFirst(page, selector, value) {
  const locator = page.locator(selector).first()
  await locator.waitFor({ timeout: 15000 })
  await locator.fill(value)
}

async function main() {
  const launchOptions = executablePath ? { headless, executablePath } : { headless }
  const browser = await chromium.launch(launchOptions)
  const page = await browser.newPage({ viewport: { width: 1366, height: 850 } })

  try {
    const optionsBody = await apiJson('/api/auth/resident/register/options')
    const complexes = ensureApiOk(optionsBody, 'load register options')
    const complexOrgId = Number((complexes && complexes[0] && complexes[0].complexOrgId) || 3)
    record('register options API', true, `complexOrgId=${complexOrgId}`)

    const registerBody = await apiJson('/api/auth/resident/register', {
      method: 'POST',
      body: JSON.stringify({
        username,
        password,
        nickname: `QA Resident ${suffix}`,
        phone,
        email: `${username}@example.com`,
        complexOrgId,
        roomNo: `QA-${suffix}`,
        emergencyContact: `QA Contact ${suffix}`,
        emergencyPhone: phone,
      }),
    })
    ensureApiOk(registerBody, 'register resident')
    record('resident self-register API', true, username)

    await page.goto(`${baseUrl}/activities`, { waitUntil: 'domcontentloaded' })
    await expectUrl(page, /\/login\?redirect=/, 'unauth resident page redirects to login')

    await page.goto(`${baseUrl}/login?mode=reset`, { waitUntil: 'networkidle' })
    await expectVisibleText(page, T.reset, 'reset password tab visible')
    await expectVisibleText(page, T.captcha, 'reset captcha button visible')

    await page.goto(`${baseUrl}/login`, { waitUntil: 'networkidle' })
    await fillFirst(page, `input[placeholder="${T.usernamePlaceholder}"]`, username)
    await fillFirst(page, `input[placeholder="${T.passwordPlaceholder}"]`, password)
    await page
      .locator('form')
      .filter({ has: page.locator(`input[placeholder="${T.passwordPlaceholder}"]`) })
      .locator('button[type="submit"]')
      .click()
    await expectUrl(page, (url) => url.pathname === '/', 'resident login enters home')
    await expectVisibleText(page, T.welcome, 'resident home welcome visible')

    await page.goto(`${baseUrl}/notices`, { waitUntil: 'networkidle' })
    await expectVisibleText(page, T.noticeList, 'notice list accessible')

    await page.goto(`${baseUrl}/activities`, { waitUntil: 'networkidle' })
    await expectVisibleText(page, T.activityList, 'activity list accessible')

    await page.goto(`${baseUrl}/activities/my`, { waitUntil: 'networkidle' })
    await expectVisibleText(page, T.my, 'my activities page accessible')

    await page.goto(`${baseUrl}/repair/create`, { waitUntil: 'networkidle' })
    await expectVisibleText(page, T.createRepair, 'repair create page accessible')
    await fillFirst(page, `input[placeholder="${T.repairTitlePlaceholder}"]`, repairTitle)
    await page.waitForTimeout(800)
    await page.reload({ waitUntil: 'networkidle' })
    const restoredTitle = await page.locator(`input[placeholder="${T.repairTitlePlaceholder}"]`).inputValue()
    if (restoredTitle !== repairTitle) {
      throw new Error(`repair draft title was not restored, got ${restoredTitle}`)
    }
    record('repair draft restores after reload', true, restoredTitle)

    await fillFirst(
      page,
      `textarea[placeholder="${T.repairDescPlaceholder}"]`,
      'QA integration test: kitchen pipe is leaking and needs repair.',
    )
    await fillFirst(page, `input[placeholder="${T.phonePlaceholder}"]`, phone)
    await fillFirst(page, `input[placeholder="${T.addressPlaceholder}"]`, `QA Building ${suffix}`)
    const tomorrow = new Date(Date.now() + 24 * 60 * 60 * 1000)
    const localDateTime = `${tomorrow.getFullYear()}-${String(tomorrow.getMonth() + 1).padStart(2, '0')}-${String(
      tomorrow.getDate(),
    ).padStart(2, '0')}T10:00`
    await page.locator('input[type="datetime-local"]').fill(localDateTime)
    await page.getByRole('button', { name: new RegExp(T.submitRepair) }).click()
    await page.waitForURL((url) => url.pathname === '/repair', { timeout: 20000 })
    record('repair submit redirects to my repair list', true, '/repair')
    await expectVisibleText(page, repairTitle, 'my repair list shows new order')

    const draftAfterSubmit = await page.evaluate(() => localStorage.getItem('smart-community:repair-create-draft'))
    if (draftAfterSubmit) {
      throw new Error('repair draft still exists after submit')
    }
    record('repair draft clears after submit', true)

    await page.goto(`${baseUrl}/dashboard`, { waitUntil: 'networkidle' })
    await page.waitForURL((url) => url.pathname === '/403' || url.pathname === '/', { timeout: 15000 })
    record('resident dashboard access is blocked', true, page.url())

    const sanitizerResult = await page.evaluate(async () => {
      const mod = await import('/src/utils/markdown.ts')
      const html = mod.renderSummaryMarkdown('<script>alert(1)</script>[bad](javascript:alert(1))\n\n**ok**', null)
      return {
        hasScript: html.includes('<script'),
        hasJavascript: html.toLowerCase().includes('javascript:'),
        hasStrong: html.includes('<strong>ok</strong>'),
      }
    })
    if (sanitizerResult.hasScript || sanitizerResult.hasJavascript || !sanitizerResult.hasStrong) {
      throw new Error(`sanitizer failed: ${JSON.stringify(sanitizerResult)}`)
    }
    record('markdown sanitizer strips dangerous content', true)

    await browser.close()
    console.log(`WEB_SMOKE_OK username=${username} repairTitle="${repairTitle}"`)
  } catch (error) {
    const repoRoot = path.resolve(__dirname, '..', '..')
    const dir = path.join(repoRoot, 'output', 'playwright')
    fs.mkdirSync(dir, { recursive: true })
    const screenshot = path.join(dir, 'web-smoke-failure.png')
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
