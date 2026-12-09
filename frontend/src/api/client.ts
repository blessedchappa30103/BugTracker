export class ApiError extends Error {
  constructor(public readonly status: number, message: string, public readonly sessionEnded = false) {
    super(message)
    this.name = 'ApiError'
  }
}

const messages: Record<number, string> = {
  400: 'Проверьте введённые данные.',
  401: 'Сессия завершена. Войдите снова.',
  403: 'Недостаточно прав или запрос отклонён защитой CSRF.',
  404: 'Запись не найдена.',
  409: 'Операция несовместима с текущим состоянием данных.',
  413: 'Файл превышает допустимый размер (20 МБ).',
  500: 'На сервере произошла ошибка. Попробуйте позже.',
}

async function send(path: string, options?: RequestInit): Promise<Response> {
  let response: Response
  try {
    response = await fetch(path, { ...options, credentials: 'include' })
  } catch {
    throw new Error('Не удалось связаться с сервером. Проверьте подключение и попробуйте снова.')
  }
  if (response.ok) return response

  const payload: unknown = await response.json().catch(() => null)
  const message = payload && typeof payload === 'object' && 'message' in payload
    && typeof payload.message === 'string' && 'status' in payload && payload.status === response.status ? payload.message : ''
  const status = response.status
  const login = path === '/api/auth/login'
  const unavailable = status === 403 && (message === 'User is unavailable' || message === 'User not found')
  const fallback = messages[status] ?? (status >= 500 ? messages[500] : 'Не удалось выполнить запрос.')
  const detail = [400, 403, 404, 409].includes(status) && message && message !== 'Access denied'
    && message.length <= 500 ? message : ''
  const error = new ApiError(status, unavailable ? 'Аккаунт заблокирован или деактивирован.'
    : login && status === 401 ? 'Проверьте email, пароль и доступность аккаунта.'
    : detail ? `${fallback} ${detail}` : fallback, unavailable || (status === 401 && !login))
  if (error.sessionEnded && path !== '/api/auth/me' && typeof window !== 'undefined') {
    window.dispatchEvent(new CustomEvent('bugtracker:session-ended', { detail: error.message }))
  }
  throw error
}

export async function request<T>(path: string, options?: RequestInit): Promise<T | undefined> {
  const response = await send(path, options)
  if (response.status === 204) return undefined
  const body = await response.text()
  if (!body.trim()) return undefined
  try {
    return JSON.parse(body) as T
  } catch {
    throw new Error('Сервер вернул ответ в неизвестном формате.')
  }
}

export async function get<T>(path: string): Promise<T> {
  const result = await request<T>(path)
  if (result === undefined || result === null) throw new Error('Сервер вернул пустой ответ.')
  return result
}

export async function mutate<T = void>(
  path: string, method: 'POST' | 'PUT' | 'PATCH' | 'DELETE', body?: unknown,
): Promise<T | undefined> {
  const csrf = await request<{ headerName: string; token: string }>('/api/auth/csrf', { cache: 'no-store' })
  if (csrf?.headerName !== 'X-XSRF-TOKEN' || typeof csrf.token !== 'string' || !csrf.token) {
    throw new Error('Не удалось подготовить безопасный запрос. Повторите попытку.')
  }
  const headers: Record<string, string> = { 'X-XSRF-TOKEN': csrf.token }
  const multipart = body instanceof FormData
  if (body !== undefined && !multipart) headers['Content-Type'] = 'application/json'
  return request<T>(path, {
    method, headers, body: multipart ? body : JSON.stringify(body),
  })
}

export function postWithCsrf<T>(path: string, body: unknown) {
  return mutate<T>(path, 'POST', body)
}

export async function downloadAttachment(id: string, filename: string) {
  const response = await send(`/api/attachments/${id}/download`)
  const url = URL.createObjectURL(await response.blob())
  const link = document.createElement('a')
  link.href = url
  link.download = filename
  link.click()
  window.setTimeout(() => URL.revokeObjectURL(url), 1000)
}
