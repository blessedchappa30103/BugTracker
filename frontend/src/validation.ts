import type { ClipboardEvent } from 'react'

export interface FormValues { fullName: string; email: string; password: string }
export type FormErrors = Partial<Record<keyof FormValues, string>>

const fullNamePattern = /^\p{L}[\p{L}\p{Mn}\p{Mc}]*(?:(?: +|[-'’])\p{L}[\p{L}\p{Mn}\p{Mc}]*)*$/u
const excludedNameCharacters = /[\u034F\u180B-\u180D\u180F\u2139\uFE00-\uFE0F\u{E0100}-\u{E01EF}]/u

export function validateFullName(value: unknown): string | undefined {
  if (typeof value !== 'string') return 'Введите ФИО.'
  const name = value.replace(/^ +| +$/g, '')
  if (!name) return 'Введите ФИО.'
  const length = [...name].length
  if (length < 2 || length > 150) return 'ФИО должно содержать от 2 до 150 символов.'
  if (!fullNamePattern.test(name) || excludedNameCharacters.test(name)) {
    return 'В ФИО допустимы только буквы, пробелы, дефисы и апострофы.'
  }
}

export function rejectMultilineNamePaste(event: ClipboardEvent<HTMLInputElement>) {
  if (!/[\r\n]/.test(event.clipboardData.getData('text'))) return
  event.preventDefault()
  const input = event.currentTarget
  input.setCustomValidity('Переносы строк в ФИО недопустимы.')
  input.reportValidity()
  input.setCustomValidity('')
}

export function validate(values: FormValues, registration: boolean): FormErrors {
  const errors: FormErrors = {}
  if (registration) {
    const nameError = validateFullName(values.fullName)
    if (nameError) errors.fullName = nameError
  }
  if (!values.email.trim()) errors.email = 'Введите email.'
  else if (values.email.trim().length > 150) errors.email = 'Максимум 150 символов.'
  else if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(values.email.trim())) errors.email = 'Введите корректный email.'
  if (!values.password) errors.password = 'Введите пароль.'
  else if (registration && [...values.password].length < 8) errors.password = 'Минимум 8 символов.'
  else if (registration && new TextEncoder().encode(values.password).length > 72)
    errors.password = 'Пароль должен занимать не более 72 байт UTF-8. Кириллица и эмодзи занимают больше одного байта.'
  return errors
}
