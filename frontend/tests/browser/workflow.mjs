import assert from 'node:assert/strict'
import { randomBytes } from 'node:crypto'
import { basename } from 'node:path'

const { firefox } = await import(process.env.PLAYWRIGHT_MODULE || 'playwright')
const url = process.env.BUGTRACKER_TEST_URL
const adminEmail = process.env.BUGTRACKER_TEST_ADMIN_EMAIL
const adminPassword = process.env.BUGTRACKER_TEST_ADMIN_PASSWORD
assert.ok(url && adminEmail && adminPassword, 'Set the test URL and credentials for an isolated database.')
const suffix = randomBytes(5).toString('hex')
const nameSuffix = suffix.replace(/[0-9]/g, digit => 'ghijklmnop'[Number(digit)])
const password = randomBytes(14).toString('hex')
const projectTitle = `QA workspace ${suffix}`
const bugTitle = `QA browser bug ${suffix}`
const screenshots = process.env.BUGTRACKER_TEST_SCREENSHOTS
const faults = []
const browser = await firefox.launch()
const users = {}
const pageFor = async () => {
  const context = await browser.newContext({ viewport: { width: 1440, height: 1000 }, acceptDownloads: true })
  const page = await context.newPage()
  page.setDefaultTimeout(10000)
  page.on('pageerror', error => faults.push(error.message))
  page.on('console', message => {
    // Firefox reports intentional cancellation when a document is replaced while a font is loading.
    if (message.text().includes('downloadable font: download failed') && message.text().includes('status=2152398850')) return
    if (message.type() === 'error' && !/^Failed to load resource|^NetworkError|^Error: HTTP/.test(message.text())) {
      faults.push(message.text())
    }
  })
  page.on('response', response => {
    if (response.status() >= 500 && response.url().includes('/api/')) {
      faults.push(`HTTP ${response.status()} ${new URL(response.url()).pathname}`)
    }
  })
  page.on('dialog', dialog => void dialog.accept())
  return page
}
const open = async (page, route) => {
  await page.goto(url + route)
  await page.evaluate(() => document.fonts.ready)
}
const heading = (page, title) => page.getByRole('heading', { name: title, exact: true }).waitFor()
const click = (page, name) => page.getByRole('button', { name, exact: true }).click()
const fill = (page, label, value) => page.getByLabel(label, { exact: true }).fill(value)
const selectNames = {
  'Менеджер': 'userId', 'Проектная роль': 'role', 'Роль': 'role', 'Членство': 'membershipStatus',
  'Разработчик': 'executorId', 'Запланированный релиз': 'releaseId', 'Закрытый баг': 'bugId',
}
const select = (page, label, value) => page.locator(`select[name="${selectNames[label]}"]`).selectOption(value)
const formButton = (page, label, caption) => page.locator('form').filter({ has: page.getByLabel(label, { exact: true }) })
  .getByRole('button', { name: caption, exact: true }).click()
const row = (page, name) => page.getByRole('row').filter({ hasText: name })
const waitApi = (page, path, method) => page.waitForResponse(response =>
  new URL(response.url()).pathname === path && response.request().method() === method,
)
async function afterApi(page, path, method, operation, expected) {
  const [response] = await Promise.all([waitApi(page, path, method), operation()])
  assert.equal(response.status(), expected, `${method} ${path}`)
  return response
}
async function login(page, email, secret = password) {
  await open(page, '/login')
  await fill(page, 'Email', email)
  await fill(page, 'Пароль', secret)
  await click(page, 'Войти')
  await heading(page, 'Проекты')
  const fonts = await page.evaluate(async () => {
    await Promise.all([400, 500, 600].map(weight => document.fonts.load(`${weight} 16px Inter`)))
    return [...document.fonts].filter(font => font.family === 'Inter').map(font => font.status)
  })
  assert.deepEqual(fonts, ['loaded', 'loaded', 'loaded'])
}
async function projectForm(page, label) {
  await fill(page, 'Название', projectTitle)
  await fill(page, 'Описание', 'Isolated browser integration scenario')
  await formButton(page, 'Название', label)
}
async function createUser(admin, name) {
  const email = `${name}.${suffix}@example.test`
  await click(admin, 'Создать пользователя')
  await fill(admin, 'Email', email)
  await fill(admin, 'Начальный пароль', password)
  if (name === 'Manager') {
    await fill(admin, 'ФИО', 'Manager123')
    await formButton(admin, 'Начальный пароль', 'Создать пользователя')
    await admin.getByRole('alert').filter({ hasText: 'В ФИО допустимы только буквы' }).waitFor()
  }
  await fill(admin, 'ФИО', name + ' ' + nameSuffix)
  const response = await afterApi(admin, '/api/users', 'POST', () =>
    formButton(admin, 'Начальный пароль', 'Создать пользователя'), 201)
  users[name] = { email, ...(await response.json()) }
}
async function release(page, base, version) {
  await open(page, base + '/releases')
  await click(page, 'Создать релиз')
  await fill(page, 'Версия', version)
  await fill(page, 'Название', 'QA release')
  await fill(page, 'Описание', 'Tested change')
  await formButton(page, 'Версия', 'Создать релиз')
  await heading(page, `${version} — QA release`)
  return new URL(page.url()).pathname
}
const sidebar = page => page.getByRole('complementary').filter({
  has: page.getByRole('navigation', { name: 'Основная навигация' }),
})
const projectLinks = page => sidebar(page).getByRole('group', { name: 'Разделы проекта' })
const contextLinks = page => sidebar(page).getByRole('group', { name: 'Рабочие области' })
const historyList = page => page.getByRole('list', { name: 'Изменения' })
const historyToggle = page => page.locator('.history-controls button')

async function shot(page, name, locator) {
  if (!screenshots) return
  await page.evaluate(() => document.fonts.ready)
  const path = screenshots + '/' + name + '.png'
  if (locator) await locator.screenshot({ path })
  else await page.screenshot({ path, fullPage: true })
}

async function checkProjectNav(page, role, active, manager) {
  await projectLinks(page).getByRole('link', { name: active, exact: true }).waitFor()
  await sidebar(page).locator('.identity small').getByText(role, { exact: true }).waitFor()
  assert.deepEqual(await projectLinks(page).getByRole('link').allTextContents(),
    manager ? ['Обзор', 'Баги', 'Назначения', 'Релизы', 'Участники'] : ['Обзор', 'Баги', 'Релизы', 'Участники'])
  assert.equal(await projectLinks(page).locator('[aria-current=page]').textContent(), active)
  assert.deepEqual(await contextLinks(page).getByRole('link').allTextContents(), ['Мои проекты'])
  const lastLink = await projectLinks(page).getByRole('link').last().boundingBox()
  const contextGroup = await contextLinks(page).boundingBox()
  assert.equal(contextGroup.y - (lastLink.y + lastLink.height), 12)
}

async function apiMutation(page, path, method, data) {
  const csrfResponse = await page.request.get(url + '/api/auth/csrf')
  assert.ok(csrfResponse.ok())
  const { headerName, token } = await csrfResponse.json()
  const response = await page.request.fetch(url + path, { method, headers: { [headerName]: token }, data })
  assert.ok(response.ok(), `${method} ${path}: HTTP ${response.status()}`)
  return response.status() === 204 ? undefined : response.json()
}

async function assertNoOverflow(page, box) {
  assert.ok(await box.evaluate(element => element.scrollWidth <= element.clientWidth + 1))
  assert.ok(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth))
}

try {
  const admin = await pageFor()
  await open(admin, '/projects')
  await admin.waitForURL('**/login')
  await login(admin, adminEmail, adminPassword)
  await open(admin, '/admin/users')
  await heading(admin, 'Управление пользователями')
  const adminNav = sidebar(admin).getByRole('group', { name: 'Разделы администрирования' })
  assert.deepEqual(await adminNav.getByRole('link').allTextContents(), ['Обзор', 'Пользователи', 'Все проекты'])
  assert.equal(await adminNav.locator('[aria-current=page]').textContent(), 'Пользователи')
  assert.deepEqual(await contextLinks(admin).getByRole('link').allTextContents(), ['Мои проекты'])
  await adminNav.getByRole('link', { name: 'Обзор' }).click()
  await heading(admin, 'Администрирование системы')
  assert.deepEqual(await admin.locator('.workspace-location > span').allTextContents(), ['Администрирование', '/', 'Обзор'])
  await shot(admin, '01-admin', sidebar(admin))
  await adminNav.getByRole('link', { name: 'Пользователи' }).click()
  await heading(admin, 'Управление пользователями')
  for (const name of ['Manager', 'Developer', 'Tester', 'Outsider']) await createUser(admin, name)
  await row(admin, users.Outsider.email).getByRole('button', { name: 'Редактировать' }).click()
  await fill(admin, 'ФИО', '<b>Лев</b>')
  await click(admin, 'Сохранить пользователя')
  await admin.getByRole('alert').filter({ hasText: 'В ФИО допустимы только буквы' }).waitFor()
  await fill(admin, 'ФИО', 'Updated outsider')
  await afterApi(admin, `/api/users/${users.Outsider.id}`, 'PUT',
    () => click(admin, 'Сохранить пользователя'), 200)
  await open(admin, '/admin/projects')
  await click(admin, 'Создать проект')
  const created = await afterApi(admin, '/api/projects', 'POST', () => projectForm(admin, 'Создать проект'), 201)
  const { id: projectId } = await created.json()
  const longProjectName = 'ИнтеграционныйПроект'.repeat(9) + suffix
  const longManagerName = 'Ш'.repeat(150)
  const longProject = await apiMutation(admin, '/api/projects', 'POST', {
    name: longProjectName, description: 'Long name sidebar fixture', repositoryUrl: null,
  })

  const longAccount = await apiMutation(admin, '/api/users', 'POST', {
    fullName: longManagerName, email: `long.${suffix}@example.test`, initialPassword: password, role: 'USER',
  })
  const shortAccount = await apiMutation(admin, '/api/users', 'POST', {
    fullName: 'Ли', email: `short.${suffix}@example.test`, initialPassword: password, role: 'USER',
  })
  const longSpacedAccount = await apiMutation(admin, '/api/users', 'POST', {
    fullName: 'Александра Анна-Мария Екатерина де ла Крус Д’Анжело Петрова',
    email: `spaced.${suffix}@example.test`, initialPassword: password, role: 'USER',
  })
  await apiMutation(admin, `/api/projects/${longProject.id}/manager/${longAccount.id}`, 'PUT')
  const adminProject = await apiMutation(admin, '/api/projects', 'POST', {
    name: 'Проект администратора ' + suffix, description: 'Membership role fixture', repositoryUrl: null,
  })
  const adminUser = await admin.request.get(url + '/api/auth/me').then(response => response.json())
  await apiMutation(admin, `/api/projects/${adminProject.id}/manager/${adminUser.id}`, 'PUT')
  await open(admin, `/projects/${adminProject.id}`)
  await projectLinks(admin).getByRole('link', { name: 'Назначения' }).waitFor()
  assert.deepEqual(await contextLinks(admin).getByRole('link').allTextContents(), ['Мои проекты', 'Администрирование'])
  await open(admin, '/admin/projects')
  assert.equal(await adminNav.locator('[aria-current=page]').textContent(), 'Все проекты')
  const base = `/projects/${projectId}`
  const api = `/api${base}`
  await row(admin, projectTitle).getByRole('button', { name: 'Назначить менеджера' }).click()
  await select(admin, 'Менеджер', users.Manager.id)
  await afterApi(admin, `${api}/manager/${users.Manager.id}`, 'PUT', () => click(admin, 'Сохранить менеджера'), 200)
  await open(admin, base)
  await admin.getByRole('alert').filter({ hasText: 'Active project membership' }).waitFor()
  assert.ok(admin.url().endsWith(base))

  const manager = await pageFor()
  const developer = await pageFor()
  const tester = await pageFor()
  const outsider = await pageFor()
  for (const [page, name] of [[manager, 'Manager'], [developer, 'Developer'], [tester, 'Tester'], [outsider, 'Outsider']]) {
    await login(page, users[name].email)
  }
  await open(outsider, base + '/bugs')
  await outsider.getByRole('alert').filter({ hasText: 'Active project membership' }).waitFor()
  assert.ok(outsider.url().endsWith('/bugs'))
  await open(manager, base)
  await checkProjectNav(manager, 'Менеджер', 'Обзор', true)
  await shot(manager, '02-manager', sidebar(manager))
  await manager.setViewportSize({ width: 390, height: 844 })
  await assertNoOverflow(manager, sidebar(manager))
  await checkProjectNav(manager, 'Менеджер', 'Обзор', true)
  await manager.setViewportSize({ width: 1440, height: 1000 })
  await click(manager, 'Редактировать проект')
  await manager.locator('textarea[name=description]').fill('Updated test project')
  await afterApi(manager, api, 'PUT', () => click(manager, 'Сохранить проект'), 200)
  await manager.getByText('Updated test project', { exact: true }).waitFor()
  await open(manager, base + '/members')
  await heading(manager, 'Участники проекта')
  async function addMember(user, role) {
    await click(manager, 'Добавить участника')
    await fill(manager, 'ID пользователя', user.id)
    await select(manager, 'Проектная роль', role)
    await afterApi(manager, api + '/members', 'PUT', () => formButton(manager, 'ID пользователя', 'Добавить участника'), 200)
  }
  await addMember(users.Developer, 'DEVELOPER')
  await addMember(users.Tester, 'TESTER')
  for (const candidate of [shortAccount, longSpacedAccount, longAccount]) {
    await apiMutation(manager, api + '/members', 'PUT', { userId: candidate.id, role: 'DEVELOPER', status: 'ACTIVE' })
  }
  const longMember = await pageFor()
  await login(longMember, longAccount.email)
  const longBase = `/projects/${longProject.id}`
  await open(longMember, longBase)
  await checkProjectNav(longMember, 'Менеджер', 'Обзор', true)
  await apiMutation(longMember, `/api${longBase}/members`, 'PUT', {
    userId: users.Manager.id, role: 'DEVELOPER', status: 'ACTIVE',
  })
  await assertNoOverflow(longMember, sidebar(longMember))
  assert.ok(await sidebar(longMember).locator('.identity-name').evaluate(el => el.scrollWidth > el.clientWidth))
  assert.equal(await sidebar(longMember).getByLabel('Проект', { exact: true }).getAttribute('title'), longProjectName)
  await longMember.setViewportSize({ width: 320, height: 700 })
  await assertNoOverflow(longMember, sidebar(longMember))
  await open(manager, base)
  await checkProjectNav(manager, 'Менеджер', 'Обзор', true)
  const exitTop = (await contextLinks(manager).boundingBox()).y
  let passMembership
  const membershipGate = new Promise(resolve => { passMembership = resolve })
  await manager.route(`**/api${longBase}/membership`, async route => {
    await membershipGate
    await route.continue()
  })
  try {
    await sidebar(manager).getByLabel('Проект', { exact: true }).selectOption(longProject.id)
    await manager.waitForURL('**' + longBase)
    await projectLinks(manager).and(manager.locator('[aria-busy=true]')).waitFor()
    assert.equal((await contextLinks(manager).boundingBox()).y, exitTop)
    assert.equal(await projectLinks(manager).getByRole('link', { name: 'Назначения' }).count(), 0)
  } finally {
    passMembership()
  }
  await checkProjectNav(manager, 'Разработчик', 'Обзор', false)
  const developerExitTop = (await contextLinks(manager).boundingBox()).y
  let resumeManagerMembership
  const managerGate = new Promise(resolve => { resumeManagerMembership = resolve })
  await manager.route(`**/api${base}/membership`, async route => {
    await managerGate
    await route.continue()
  })
  try {
    await sidebar(manager).getByLabel('Проект', { exact: true }).selectOption(projectId)
    await manager.waitForURL('**' + base)
    await projectLinks(manager).and(manager.locator('[aria-busy=true]')).waitFor()
    assert.equal((await contextLinks(manager).boundingBox()).y, developerExitTop)
  } finally {
    resumeManagerMembership()
  }
  await checkProjectNav(manager, 'Менеджер', 'Обзор', true)
  await projectLinks(manager).getByRole('link', { name: 'Участники' }).click()
  await heading(manager, 'Участники проекта')
  await checkProjectNav(manager, 'Менеджер', 'Участники', true)
  await addMember(users.Outsider, 'TESTER')
  await row(manager, 'Updated outsider').getByRole('button', { name: 'Изменить участие' }).click()
  await select(manager, 'Роль', 'DEVELOPER')
  await afterApi(manager, api + '/members', 'PUT', () => click(manager, 'Сохранить'), 200)
  await manager.reload()
  await row(manager, 'Updated outsider').filter({
    has: manager.locator('td > .badge-developer'),
  }).getByRole('button', { name: 'Изменить участие' }).click()
  assert.equal(await row(manager, 'Updated outsider').count(), 1)
  await select(manager, 'Членство', 'INACTIVE')
  await afterApi(manager, api + '/members', 'PUT', () => click(manager, 'Сохранить'), 200)
  await row(manager, 'Updated outsider').waitFor({ state: 'detached' })

  await open(tester, base + '/bugs')
  await click(tester, 'Создать баг')
  await fill(tester, 'Название', 'Disposable bug')
  await fill(tester, 'Описание', 'Soft-delete browser scenario')
  const deleted = await afterApi(tester, api + '/bugs', 'POST', () => formButton(tester, 'Название', 'Создать баг'), 201)
  const { id: deletedId } = await deleted.json()
  await historyList(tester).locator('li').waitFor()
  assert.equal(await historyList(tester).locator('li').count(), 1)
  assert.equal(await historyToggle(tester).count(), 0)
  await afterApi(tester, `/api/bugs/${deletedId}`, 'DELETE', () => click(tester, 'Удалить баг'), 204)
  await tester.waitForURL('**/bugs')
  await click(tester, 'Создать баг')
  await fill(tester, 'Название', bugTitle)
  const description = tester.getByLabel('Описание', { exact: true })
  assert.equal(await description.getAttribute('maxlength'), '10000')
  await tester.evaluate(() => {
    const source = document.createElement('textarea')
    source.id = 'qa-clipboard-source'
    source.value = '😀'.repeat(5001)
    document.body.append(source)
  })
  const clipboardSource = tester.locator('#qa-clipboard-source')
  await clipboardSource.press('Control+a')
  await clipboardSource.press('Control+c')
  await description.press('Control+v')
  await tester.getByText('Вставка отменена.', { exact: false }).waitFor()
  await clipboardSource.evaluate(element => element.remove())
  assert.equal(await description.inputValue(), '')
  await fill(tester, 'Описание', 'Problem reproduced in Firefox')
  const bugResponse = await afterApi(tester, api + '/bugs', 'POST', () => formButton(tester, 'Название', 'Создать баг'), 201)
  const { id: bugId } = await bugResponse.json()
  const bugPath = `${base}/bugs/${bugId}`
  const bugApi = `/api/bugs/${bugId}`
  await heading(tester, bugTitle)
  await click(tester, 'Редактировать баг')
  await fill(tester, 'Шаги воспроизведения', 'Open the test page')
  await afterApi(tester, bugApi, 'PUT', () => click(tester, 'Сохранить баг'), 200)
  await fill(tester, 'Новый комментарий', 'Original comment')
  await afterApi(tester, bugApi + '/comments', 'POST', () => click(tester, 'Отправить комментарий'), 201)
  const commentInput = tester.getByLabel('Новый комментарий', { exact: true })
  assert.equal(await commentInput.getAttribute('maxlength'), '5000')
  const commentCounter = await commentInput.getAttribute('aria-describedby')
  await tester.getByText('0 / 5000', { exact: true }).and(tester.locator(`[id="${commentCounter}"]`)).waitFor()
  await tester.waitForFunction(() => document.querySelectorAll('.history li').length === 3)
  assert.equal(await historyToggle(tester).count(), 0)
  await click(tester, 'Редактировать комментарий')
  await tester.locator('form').filter({ has: tester.getByRole('button', { name: 'Сохранить', exact: true }) })
    .locator('textarea[name=content]').fill('Updated comment')
  await click(tester, 'Сохранить')
  await tester.getByText('Updated comment', { exact: true }).waitFor()
  const fileInput = tester.locator('input[type=file]')
  assert.ok((await fileInput.getAttribute('accept')).includes('.zip'))
  await fileInput.setInputFiles({ name: 'rejected.exe', mimeType: 'application/octet-stream', buffer: Buffer.from('QA fixture') })
  await tester.getByRole('alert').filter({ hasText: 'Недопустимый формат' }).waitFor()
  assert.equal(await fileInput.inputValue(), '')
  await tester.locator('input[type=file]').setInputFiles({ name: 'too-big.txt', mimeType: 'text/plain', buffer: Buffer.alloc(20 * 1024 * 1024 + 1) })
  await click(tester, 'Загрузить файл')
  await tester.getByRole('alert').filter({ hasText: 'Максимальный размер файла' }).waitFor()
  await tester.locator('input[type=file]').setInputFiles({ name: 'qa.txt', mimeType: 'text/plain', buffer: Buffer.from('BugTracker integration') })
  await afterApi(tester, bugApi + '/attachments', 'POST', () => click(tester, 'Загрузить файл'), 201)
  const [download] = await Promise.all([tester.waitForEvent('download'), click(tester, 'qa.txt')])
  assert.equal(basename(download.suggestedFilename()), 'qa.txt')
  assert.equal(await download.failure(), null)
  await afterApi(tester, bugApi + '/submit-for-fix', 'POST', () => click(tester, 'Передать на исправление'), 200)

  const publishedPath = await release(manager, base, '1.2.3')
  const releaseId = publishedPath.split('/').at(-1)
  await open(manager, base + '/assignments')
  const candidateRows = manager.locator('label.candidate')
  await candidateRows.nth(3).waitFor()
  for (const [width, height] of [[1920, 1200], [1440, 900], [390, 844], [320, 760]]) {
    await manager.setViewportSize({ width, height })
    const positions = await candidateRows.evaluateAll(rows => rows.map(label =>
      [...label.children].map(element => element.getBoundingClientRect().x)))
    assert.equal(positions.length, 4)
    for (const position of positions) {
      assert.deepEqual(position, positions[0], `Candidate column alignment at ${width}px`)
    }
    await assertNoOverflow(manager, manager.locator('.candidate-list'))
    const longName = manager.getByText(longManagerName, { exact: true })
    assert.ok(await longName.evaluate(element => {
      const range = document.createRange()
      range.selectNodeContents(element)
      return range.getClientRects().length > 1
    }), `Long name wraps at ${width}px`)
  }
  const developerRadio = manager.getByRole('radio', { name: users.Developer.fullName })
  const developerRow = candidateRows.filter({ has: developerRadio })
  await developerRow.locator('span').last().click()
  assert.ok(await developerRadio.isChecked())
  await developerRadio.press('ArrowDown')
  assert.equal(await developerRadio.isChecked(), false)
  const selectedRadio = manager.locator('.candidate input:checked')
  assert.equal(await selectedRadio.count(), 1)
  await selectedRadio.press('ArrowUp')
  assert.ok(await developerRadio.isChecked())
  await candidateRows.filter({ has: manager.getByRole('radio', { name: shortAccount.fullName, exact: true }) })
    .locator('.avatar').click()
  assert.equal(await selectedRadio.inputValue(), shortAccount.id)
  await developerRadio.press('Space')
  assert.ok(await developerRadio.isChecked())
  await manager.setViewportSize({ width: 1440, height: 1000 })
  const assignment = await afterApi(manager, bugApi + '/assignments', 'POST', () => click(manager, 'Назначить исполнителя'), 201)
  assert.equal((await assignment.json()).executorId, users.Developer.id)
  await manager.getByText('Назначение выполнено', { exact: true }).waitFor()
  await open(manager, bugPath)
  await afterApi(manager, bugApi + '/assignments/cancel', 'POST', () => click(manager, 'Отменить назначение'), 200)
  await select(manager, 'Разработчик', users.Developer.id)
  await afterApi(manager, bugApi + '/assignments', 'POST', () => click(manager, 'Назначить исполнителя'), 201)
  await fill(manager, 'Срок исправления', '2030-01-01T12:00')
  await afterApi(manager, bugApi + '/deadline', 'PATCH', () => click(manager, 'Сохранить дедлайн'), 200)
  await select(manager, 'Запланированный релиз', releaseId)
  await afterApi(manager, bugApi + '/planned-release/' + releaseId, 'PUT', () => click(manager, 'Назначить целевой релиз'), 200)

  await open(developer, base + '/bugs?assignedToMe=true')
  await checkProjectNav(developer, 'Разработчик', 'Баги', false)
  await shot(developer, '03-developer', sidebar(developer))
  await developer.getByRole('link', { name: bugTitle, exact: true }).click()
  await afterApi(developer, bugApi + '/start-work', 'POST', () => click(developer, 'Начать работу'), 200)
  await fill(developer, 'URL', 'https://git.example.test/repo/commit/1')
  const ref = await afterApi(developer, bugApi + '/references', 'POST', () => click(developer, 'Добавить ссылку'), 201)
  const { id: refId } = await ref.json()
  await click(developer, 'Редактировать ссылку')
  const editRefForm = developer.locator('form').filter({ has: developer.getByRole('button', { name: 'Сохранить ссылку', exact: true }) })
  await editRefForm.locator('select[name=type]').selectOption('MR')
  await afterApi(developer, `/api/references/${refId}`, 'PUT', () => click(developer, 'Сохранить ссылку'), 200)
  await afterApi(developer, bugApi + '/submit-for-verification', 'POST', () => click(developer, 'Передать на проверку'), 200)
  await open(tester, bugPath)
  await fill(tester, 'Комментарий тестировщика', 'Still reproduces')
  await afterApi(tester, bugApi + '/verifications', 'POST', () => click(tester, 'Не исправлено'), 200)
  await tester.getByText('Still reproduces', { exact: true }).waitFor()
  await developer.reload()
  await afterApi(developer, bugApi + '/submit-for-verification', 'POST', () => click(developer, 'Передать на проверку'), 200)
  await tester.reload()
  await afterApi(tester, bugApi + '/verifications', 'POST', () => click(tester, 'Исправлено'), 200)
  await tester.getByText('Нет активного назначения', { exact: true }).waitFor()

  await open(manager, publishedPath)
  await select(manager, 'Закрытый баг', bugId)
  await afterApi(manager, `/api/releases/${releaseId}/bugs/${bugId}`, 'POST', () => click(manager, 'Добавить баг'), 201)
  await afterApi(manager, `/api/releases/${releaseId}/publish`, 'POST', () => click(manager, 'Опубликовать'), 200)
  await manager.getByText('Выпущено', { exact: true }).waitFor()
  await heading(manager, 'История релиза')
  await historyList(manager).getByText('Запланирован → Опубликован', { exact: true }).waitFor()
  await historyList(manager).getByText('Запланировано → Выпущено', { exact: true }).waitFor()
  await checkProjectNav(manager, 'Менеджер', 'Релизы', true)
  assert.equal(await historyToggle(manager).count(), 0)

  const cancelledPath = await release(manager, base, '2.0.0')
  const cancelledId = cancelledPath.split('/').at(-1)
  await select(manager, 'Закрытый баг', bugId)
  await afterApi(manager, `/api/releases/${cancelledId}/bugs/${bugId}`, 'POST', () => click(manager, 'Добавить баг'), 201)
  await afterApi(manager, `/api/releases/${cancelledId}/bugs/${bugId}/cancel`, 'POST', () => click(manager, 'Исключить из релиза'), 200)
  await manager.getByText('В состав не включены баги.', { exact: true }).waitFor()
  await afterApi(manager, `/api/releases/${cancelledId}/cancel`, 'POST', () => click(manager, 'Отменить релиз'), 200)
  await manager.locator('.page-heading').getByText('Отменён', { exact: true }).waitFor()

  await checkProjectNav(tester, 'Тестировщик', 'Баги', false)
  const historyCard = tester.locator('.panel').filter({
    has: tester.getByRole('heading', { name: 'История изменений', exact: true }),
  })
  await historyCard.locator('.history-preview li').first().waitFor()
  const list = historyList(tester)
  const toggle = historyToggle(tester)
  assert.equal(await list.locator('li').count(), 3)
  assert.equal(await list.evaluate(el => getComputedStyle(el).overflowY), 'visible')
  const csrfFree = await tester.request.get(url + bugApi + '/history')
  assert.ok(csrfFree.ok())
  const changes = await csrfFree.json()
  assert.equal(await toggle.textContent(), `Показать ещё ${changes.length - 3}`)
  assert.deepEqual(await list.locator('time').evaluateAll(items => items.map(item => item.dateTime)),
    changes.slice(0, 3).map(entry => entry.changedAt))
  await list.getByText('На проверке → Закрыт', { exact: true }).waitFor()
  await list.getByText('Активно → Завершено', { exact: true }).waitFor()
  await list.getByText('В работе → На проверке', { exact: true }).waitFor()
  await shot(tester, '04-history-collapsed', historyCard)
  await toggle.focus()
  await toggle.press('Enter')
  assert.equal(await toggle.getAttribute('aria-expanded'), 'true')
  assert.equal(await list.getAttribute('id'), await toggle.getAttribute('aria-controls'))
  assert.equal(await list.locator('li').count(), changes.length)
  await list.getByText('Commit → Merge Request', { exact: true }).waitFor()
  await list.getByText('Original comment → Updated comment', { exact: true }).waitFor()
  await tester.waitForFunction(() => document.querySelector('.history')?.tabIndex === 0)
  assert.ok(await list.evaluate(el => el.scrollHeight > el.clientHeight))
  await shot(tester, '05-history-expanded', historyCard)
  await list.focus()
  await list.press('End')
  await tester.waitForFunction(() => document.querySelector('.history').scrollTop > 0)
  await toggle.focus()
  await toggle.press('Space')
  assert.equal(await toggle.getAttribute('aria-expanded'), 'false')
  assert.ok(await toggle.evaluate(el => el === document.activeElement))
  assert.equal(await list.locator('li').count(), 3)
  assert.equal(await list.evaluate(el => el.scrollTop), 0)

  const secondBug = await apiMutation(tester, api + '/bugs', 'POST', {
    title: 'Long history fixture', description: 'Browser fixture for a second bug',
    priority: 'LOW', stepsToReproduce: '', expectedResult: '', actualResult: '', deadline: null,
  })
  for (let index = 0; index < 3; index++) {
    await apiMutation(tester, `/api/bugs/${secondBug.id}/comments`, 'POST', {
      content: index === 2 ? 'НепрерывноеДлинноеЗначение'.repeat(150) : 'Test change ' + index,
    })
  }
  await toggle.click()
  await projectLinks(tester).getByRole('link', { name: 'Баги', exact: true }).click()
  await tester.getByRole('link', { name: 'Long history fixture', exact: true }).click()
  await heading(tester, 'Long history fixture')
  await historyCard.getByRole('button', { name: 'Показать ещё 1', exact: true }).waitFor()
  assert.equal(await toggle.getAttribute('aria-expanded'), 'false')
  assert.equal(await list.evaluate(el => getComputedStyle(el).overflowY), 'visible')
  assert.equal(await list.evaluate(el => el.scrollHeight), await list.evaluate(el => el.clientHeight))
  const sidebarBefore = await sidebar(tester).boundingBox()
  await tester.evaluate(() => window.scrollTo(0, document.documentElement.scrollHeight))
  assert.ok(await tester.evaluate(() => scrollY > 100))
  assert.deepEqual(await sidebar(tester).boundingBox(), sidebarBefore)
  const logoutPosition = await sidebar(tester).getByRole('button', { name: 'Выйти' }).boundingBox()
  assert.ok(logoutPosition.y > 800 && logoutPosition.y + logoutPosition.height <= 1000)
  for (const width of [320, 390, 768]) {
    await tester.setViewportSize({ width, height: 844 })
    await assertNoOverflow(tester, sidebar(tester))
    await assertNoOverflow(tester, list)
  }
  await tester.setViewportSize({ width: 390, height: 844 })
  await open(tester, bugPath)
  await historyToggle(tester).waitFor()
  await assertNoOverflow(tester, sidebar(tester))
  await shot(tester, '06-narrow')

  await open(admin, '/admin/users')
  const outsiderRow = row(admin, users.Outsider.email)
  await outsiderRow.getByRole('button', { name: 'Заблокировать', exact: true }).click()
  await outsiderRow.getByRole('button', { name: 'Разблокировать', exact: true }).waitFor()
  await open(outsider, '/profile')
  await outsider.waitForURL('**/login')
  await outsider.getByRole('status').filter({ hasText: 'Аккаунт заблокирован или деактивирован.' }).waitFor()
  await outsiderRow.getByRole('button', { name: 'Разблокировать', exact: true }).click()
  await outsiderRow.getByRole('button', { name: 'Заблокировать', exact: true }).waitFor()
  await login(outsider, users.Outsider.email)
  await outsiderRow.getByRole('button', { name: 'Деактивировать', exact: true }).click()
  await outsiderRow.getByRole('button', { name: 'Активировать', exact: true }).waitFor()
  await open(outsider, '/profile')
  await outsider.waitForURL('**/login')

  await open(admin, '/admin/projects')
  await afterApi(admin, api + '/archive', 'POST', () => row(admin, projectTitle)
    .getByRole('button', { name: 'Архивировать', exact: true }).click(), 200)
  await open(manager, bugPath)
  await manager.getByText('Архивный проект · только просмотр', { exact: true }).waitFor()
  assert.equal(await manager.getByRole('button', { name: 'Сохранить дедлайн', exact: true }).count(), 0)
  await checkProjectNav(manager, 'Менеджер', 'Баги', false)
  await historyToggle(manager).waitFor()
  await manager.setViewportSize({ width: 390, height: 844 })
  assert.equal(await manager.evaluate(() => document.documentElement.scrollWidth <= innerWidth), true)
  await open(manager, '/profile')
  await fill(manager, 'Текущий пароль', password)
  await fill(manager, 'Новый пароль', password + 'Updated')
  await afterApi(manager, '/api/auth/change-password', 'POST', () => click(manager, 'Сменить пароль'), 204)
  await manager.waitForURL('**/login')
  await login(manager, users.Manager.email, password + 'Updated')
  await afterApi(manager, '/api/auth/logout', 'POST', () => click(manager, 'Выйти'), 204)
  await open(manager, base)
  await manager.waitForURL('**/login')

  const invalidatedCookies = await tester.context().cookies()
  await afterApi(tester, '/api/auth/logout', 'POST', () => click(tester, 'Выйти'), 204)
  await tester.context().addCookies(invalidatedCookies)
  await tester.goto(url + bugPath)
  await tester.waitForURL('**/login')
  const newUser = await pageFor()
  await open(newUser, '/register')
  await fill(newUser, 'Email', `self.${suffix}@example.test`)
  await fill(newUser, 'Пароль', password)
  await fill(newUser, 'ФИО', 'Я')
  await click(newUser, 'Зарегистрироваться')
  await newUser.locator('#fullName-error').filter({ hasText: 'от 2 до 150 символов' }).waitFor()
  await fill(newUser, 'ФИО', ' ' + '𐐀'.repeat(150) + ' ')
  const registered = await afterApi(newUser, '/api/auth/register', 'POST', () => click(newUser, 'Зарегистрироваться'), 201)
  assert.equal((await registered.json()).fullName, '𐐀'.repeat(150))
  await heading(newUser, 'Вы успешно зарегистрировались!')
  await open(newUser, '/projects')
  await newUser.waitForURL('**/login')
  assert.deepEqual(faults, [])
  console.log('PASS: Firefox workflow against real Spring Boot and PostgreSQL.')
} finally {
  await browser.close()
}
