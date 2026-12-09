import { test } from 'node:test'
import assert from 'node:assert/strict'
import { createRequire } from 'node:module'
import { build } from 'esbuild'
import React from 'react'
import { renderToString } from 'react-dom/server'

const compiled = await build({
  entryPoints: ['src/components/WorkspaceUI.tsx'], bundle: true, write: false,
  platform: 'node', format: 'cjs', packages: 'external', jsx: 'automatic',
})
const module = { exports: {} }
new Function('require', 'module', 'exports', compiled.outputFiles[0].text)(createRequire(import.meta.url), module, module.exports)
const { History } = module.exports

const uuid = 'a1234567-1234-1234-1234-123456789abc'
function show(kind, entries) {
  const changes = entries.map(([fieldName, oldValue, newValue], id) => ({
    id, fieldName, oldValue, newValue, changedAt: '2025-01-01T10:00:00Z', changedByFullName: 'Тестировщик',
  }))
  return renderToString(React.createElement(History, { kind, changes })).replaceAll('<!-- -->', '')
}

test('history resolves each enum in the context of its field and entity', () => {
  const bug = show('bug', [
    ['status', 'ON_VERIFICATION', 'CLOSED'],
    ['assignmentStatus', 'ACTIVE', 'COMPLETED'],
    ['priority', 'HIGH', 'CRITICAL'],
    [`reference.${uuid}.type`, 'COMMIT', 'MR'],
    ['status', 'IN_PROGRESS', 'PUBLISHED'],
  ])
  for (const text of ['>Статус<', '>Статус назначения<', 'На проверке → Закрыт', 'Активно → Завершено',
    'Высокий → Критический', 'Тип ссылки · ' + uuid, 'Commit → Merge Request', 'В работе → PUBLISHED']) {
    assert.ok(bug.includes(text), text)
  }
  const release = show('release', [
    ['status', 'PLANNED', 'PUBLISHED'],
    [`bug.${uuid}.status`, 'PLANNED', 'RELEASED'],
    ['status', 'OPEN', 'constructor'],
  ])
  for (const text of ['Запланирован → Опубликован', 'Статус бага в релизе · ' + uuid,
    'Запланировано → Выпущено', 'OPEN → constructor']) assert.ok(release.includes(text), text)
})

test('history preserves free text, UUIDs and unfamiliar fields or values', () => {
  const content = show('bug', [
    ['description', 'ACTIVE', 'CLOSED'],
    [`comment.${uuid}`, null, 'IN_PROGRESS'],
    [`attachment.${uuid}`, null, 'MR'],
    [`reference.${uuid}.description`, null, 'COMMIT'],
    [`reference.${uuid}.url`, null, 'https://example.test/CLOSED'],
    ['executor', null, uuid],
    ['futureStatus', 'ACTIVE', 'NEW_STATUS'],
    ['constructor', null, 'PUBLISHED'],
  ])
  for (const text of ['>Описание<', 'ACTIVE → CLOSED', 'Комментарий · ' + uuid, '— → IN_PROGRESS',
    'Вложение · ' + uuid, '— → MR', 'Описание ссылки · ' + uuid, '— → COMMIT',
    'URL ссылки · ' + uuid, '— → https://example.test/CLOSED', '— → ' + uuid, '>futureStatus<',
    'ACTIVE → NEW_STATUS', '>constructor<', '— → PUBLISHED']) assert.ok(content.includes(text), text)
})
