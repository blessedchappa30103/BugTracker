import { test } from 'node:test'
import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import ts from 'typescript'
async function load(path) {
 const source = await readFile(new URL(path, import.meta.url), 'utf8')
 const { outputText } = ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ES2022 } })
 return import('data:text/javascript;base64,' + Buffer.from(outputText).toString('base64'))
}
const { validate, validateFullName, rejectMultilineNamePaste } = await load('../src/validation.ts')
const { postWithCsrf } = await load('../src/api/client.ts')
test('validation and BCrypt UTF-8 boundary', () => {
 const v = { fullName: 'Иван', email: 'test@example.com', password: 'я'.repeat(36) }
 assert.deepEqual(validate(v, true), {})
 assert.ok(validate({ ...v, password: 'я'.repeat(37) }, true).password)
 assert.ok(validate({ ...v, password: '1234567' }, true).password)
 assert.ok(validate({ ...v, email: 'invalid' }, true).email)
 assert.ok(validate({ ...v, fullName: 'a'.repeat(151) }, true).fullName)
 assert.equal(Object.keys(validate({fullName:'',email:'',password:''}, true)).length, 3)
 assert.deepEqual(validate({ ...v, password: '123' }, false), {})
})

test('full names use the same Unicode boundaries and separators as the backend', () => {
 for (const name of ['Ян', '  Иван  Петров ', "Anne-Marie O'Neil", ' Jose\u0301 D’Angelo ',
  '王小明', ' ' + '𐐀'.repeat(150) + ' ']) {
  assert.equal(validateFullName(name), undefined, name)
 }
 for (const name of [undefined, null, '', '  ', 'Я', '𐐀', '𐐀'.repeat(151), 'Анна9', 'Анна 😀',
  '<b>Лев</b>', 'Анна\tМария', '\tАнна', 'Анна\n', 'Анна\rМария', 'Анна\u0001', 'Анна\u200D',
  'Анна\u00A0', '\u0301\u0308', '-’', '-Анна', 'Анна--Мария', 'Анна A\uFE0F', 'Анна ℹ']) {
  assert.ok(validateFullName(name), JSON.stringify(name))
 }
})

test('pasting line breaks into a single-line name input is rejected before the browser strips them', () => {
 const actions = []
 const event = {
  clipboardData: { getData: () => 'Анна\nМария' },
  preventDefault: () => actions.push('prevented'),
  currentTarget: {
   setCustomValidity: message => actions.push(message),
   reportValidity: () => actions.push('reported'),
  },
 }
 rejectMultilineNamePaste(event)
 assert.deepEqual(actions, ['prevented', 'Переносы строк в ФИО недопустимы.', 'reported', ''])
})
test('fresh CSRF, cookies, empty login response and safe errors', async () => {
 const original = globalThis.fetch
 const calls = []
 let token = 0
 globalThis.fetch = async (path, options) => {
  calls.push({ path, options })
  return path.endsWith('/csrf') ? Response.json({ headerName: 'X-XSRF-TOKEN', token: 'token-' + ++token }) : new Response(null)
 }
 try {
  await postWithCsrf('/api/auth/login', {})
  await postWithCsrf('/api/auth/login', {})
  assert.deepEqual(calls.map(c => c.path), ['/api/auth/csrf','/api/auth/login','/api/auth/csrf','/api/auth/login'])
  assert.ok(calls.every(c => c.options.credentials === 'include'))
  assert.equal(calls[1].options.headers['X-XSRF-TOKEN'], 'token-1')
  assert.equal(calls[3].options.headers['X-XSRF-TOKEN'], 'token-2')
  for (const status of [400,401,403,409,500]) {
   for (const body of ['', 'Stack trace: secret', '{"message":"secret"}']) {
    globalThis.fetch = async path => path.endsWith('/csrf') ? Response.json({headerName:'X-XSRF-TOKEN',token:'token'}) : new Response(body,{status})
    await assert.rejects(postWithCsrf('/api/auth/login', {}), e => e.status === status && !e.message.includes('secret'))
   }
  }
  globalThis.fetch = async () => { throw new TypeError('Failed to fetch') }
  await assert.rejects(postWithCsrf('/api/auth/login', {}), /Не удалось связаться/)
  globalThis.fetch = async () => new Response('invalid')
  await assert.rejects(postWithCsrf('/api/auth/login', {}), /неизвестном формате/)
 } finally { globalThis.fetch = original }
})

test('multipart keeps browser boundary and protected errors distinguish session loss from project permissions', async () => {
 const { mutate, request } = await load('../src/api/client.ts')
 const original = globalThis.fetch
 try {
  const attachment = new FormData()
  attachment.append('file', new Blob(['sample']), 'qa.txt')
  globalThis.fetch = async (path, options) => {
   if (path.endsWith('/csrf')) return Response.json({ headerName: 'X-XSRF-TOKEN', token: 'qa-token' })
   assert.equal(options.headers['Content-Type'], undefined)
   assert.equal(options.headers['X-XSRF-TOKEN'], 'qa-token')
   assert.equal(options.credentials, 'include')
   assert.equal(options.body, attachment)
   return new Response(null, { status: 204 })
  }
  assert.equal(await mutate('/api/bugs/test/attachments', 'POST', attachment), undefined)
  for (const [status, message, sessionEnded] of [
   [401, 'Authentication required', true],
   [403, 'Active project membership is required', false],
   [403, 'User is unavailable', true],
   [413, 'Uploaded file exceeds the maximum allowed size', false],
  ]) {
   globalThis.fetch = async () => Response.json({ status, message }, { status })
   await assert.rejects(request('/api/projects/test'), error => error.status === status && error.sessionEnded === sessionEnded)
  }
 } finally { globalThis.fetch = original }
})
