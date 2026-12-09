export interface FormValues { fullName: string; email: string; password: string }
export type FormErrors = Partial<Record<keyof FormValues, string>>

export function validate(values: FormValues, registration: boolean): FormErrors {
  const errors: FormErrors = {}
  if (registration) {
    if (!values.fullName.trim()) errors.fullName = 'Введите ФИО.'
    else if (values.fullName.length > 150) errors.fullName = 'Максимум 150 символов.'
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
