import { test } from 'node:test'
import assert from 'node:assert/strict'
import { createRequire } from 'node:module'
import { build } from 'esbuild'
import React from 'react'
import { renderToString } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'

const compiled = await build({ entryPoints: ['src/App.tsx'], bundle: true, write: false, platform: 'node', format: 'cjs', packages: 'external', jsx: 'automatic' })
const module = { exports: {} }
new Function('require', 'module', 'exports', compiled.outputFiles[0].text)(createRequire(import.meta.url), module, module.exports)
const App = module.exports.default
function render(entry) {
 return renderToString(React.createElement(MemoryRouter, { initialEntries: [entry] }, React.createElement(App)))
}
test('login and registration routes render their forms', () => {
 const login = render('/login')
 assert.ok(login.includes('Добро пожаловать'))
 assert.ok(login.includes('Войдите в свою учётную запись'))
 assert.ok(!login.includes('name="fullName"'))
 const registration = render('/register')
 assert.ok(registration.includes('Создать аккаунт'))
 assert.ok(registration.includes('name="fullName"'))
})
test('success content requires valid navigation state', () => {
 assert.ok(render({ pathname: '/success', state: { operation: 'register' } }).includes('Вы успешно зарегистрировались!'))
 assert.ok(render({ pathname: '/success', state: { operation: 'login' } }).includes('Вы успешно вошли!'))
 assert.ok(!render('/success').includes('success-content'))
 assert.ok(!render({ pathname: '/success', state: { operation: 'invalid' } }).includes('success-content'))
})
