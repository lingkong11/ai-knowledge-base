/**
 * API 统一封装
 * 
 * 特性：
 * - 自动携带 JWT Token（从 localStorage 读取）
 * - 401 响应自动跳转登录页
 * - 统一错误处理
 * - 统一响应格式 { code, data, message }
 */
import axios from 'axios'

const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || '/api'

// ─── Axios 实例 ────────────────────────────────────────────────
// 响应拦截器会把 { code, data, message } 解包为 data，故方法返回 Promise<T> 而非 AxiosResponse。
type UnwrappedApi = {
  get<T = any>(url: string, config?: any): Promise<T>
  post<T = any>(url: string, data?: any, config?: any): Promise<T>
  put<T = any>(url: string, data?: any, config?: any): Promise<T>
  patch<T = any>(url: string, data?: any, config?: any): Promise<T>
  delete<T = any>(url: string, config?: any): Promise<T>
}

const http = axios.create({
  baseURL: API_BASE_URL,
  timeout: 60000,
  headers: { 'Content-Type': 'application/json' }
})

// ─── 请求拦截器：自动附加 Token ─────────────────────────────────
http.interceptors.request.use(
  (config) => {
    const token = localStorage.getItem('accessToken')
    if (token) {
      config.headers.Authorization = `Bearer ${token}`
    }
    return config
  },
  (error) => Promise.reject(error)
)

// ─── 响应拦截器：统一处理错误 ───────────────────────────────────
http.interceptors.response.use(
  (response) => {
    // 解包 ApiResponse 格式：{ code, data, message }
    const payload = response.data
    if (payload && typeof payload.code === 'number') {
      if (payload.code !== 0) {
        // 业务错误
        return Promise.reject(new Error(payload.message || '请求失败'))
      }
      return payload.data  // 成功时直接返回 data
    }
    return response.data
  },
  (error) => {
    // HTTP 错误处理
    const status = error.response?.status
    const message = error.response?.data?.message || error.message || '网络错误'

    if (status === 401) {
      // Token 失效，清除本地存储并跳转登录
      localStorage.removeItem('accessToken')
      localStorage.removeItem('refreshToken')
      localStorage.removeItem('user')
      window.location.href = '/login'
      return Promise.reject(new Error('登录已过期，请重新登录'))
    }

    if (status === 403) {
      return Promise.reject(new Error('无权限执行此操作'))
    }

    if (status === 404) {
      return Promise.reject(new Error(message))
    }

    console.error('[API Error]', status, message)
    return Promise.reject(new Error(message))
  }
)

const api = http as unknown as UnwrappedApi

// ═══════════════════════════════════════════════════════════════════
// 认证 API
// ═══════════════════════════════════════════════════════════════════
export const authApi = {
  /** 注册 */
  register: (data: { username: string; password: string; email: string }) =>
    api.post('/auth/register', data),

  /** 登录 */
  login: (data: { username: string; password: string }) =>
    api.post('/auth/login', data),

  /** 刷新 Token */
  refresh: (refreshToken: string) =>
    api.post('/auth/refresh', { refreshToken }),

  /** 获取当前用户信息 */
  me: () => api.get('/auth/me'),

  /** 登出 */
  logout: () => api.post('/auth/logout')
}

// ═══════════════════════════════════════════════════════════════════
// 知识库 API
// ═══════════════════════════════════════════════════════════════════
export const knowledgeApi = {
  /** 获取当前用户可访问的知识库列表 */
  list: () => api.get('/knowledge'),

  /** 获取知识库详情（含当前用户权限级别） */
  getById: (id: string) => api.get(`/knowledge/${id}`),

  /** 创建知识库 */
  create: (data: {
    name: string
    description?: string
    chunkSize?: number
    chunkOverlap?: number
    categoryId?: string
  }) => api.post('/knowledge', data),

  /** 更新知识库 */
  update: (id: string, data: Record<string, unknown>) =>
    api.put(`/knowledge/${id}`, data),

  /** 删除知识库 */
  delete: (id: string) => api.delete(`/knowledge/${id}`),

  /** 获取知识库权限列表（属主） */
  getPermissions: (id: string) => api.get(`/knowledge/${id}/permissions`),

  /** 授予权限（属主） */
  grantPermission: (id: string, userId: string, permission: string) =>
    api.post(`/knowledge/${id}/permissions`, { userId, permission }),

  /** 撤销权限（属主） */
  revokePermission: (id: string, userId: string) =>
    api.delete(`/knowledge/${id}/permissions/${userId}`)
}

// ═══════════════════════════════════════════════════════════════════
// 文档 API
// ═══════════════════════════════════════════════════════════════════
export const documentApi = {
  /** 上传文档 */
  upload: (knowledgeBaseId: string, file: File) => {
    const formData = new FormData()
    formData.append('knowledgeBaseId', knowledgeBaseId)
    formData.append('file', file)
    return api.post('/documents/upload', formData, {
      headers: { 'Content-Type': 'multipart/form-data' }
    })
  },

  /** 获取文档列表 */
  list: (knowledgeBaseId: string) =>
    api.get(`/documents?knowledgeBaseId=${knowledgeBaseId}`),

  /** 搜索文档 */
  search: (knowledgeBaseId: string, keyword: string) =>
    api.get(`/documents/search?knowledgeBaseId=${knowledgeBaseId}&keyword=${encodeURIComponent(keyword)}`),

  /** 获取文档统计 */
  getStats: (knowledgeBaseId: string) =>
    api.get(`/documents/stats?knowledgeBaseId=${knowledgeBaseId}`),

  /** 获取文档详情 */
  getById: (id: string) => api.get(`/documents/${id}`),

  /** 获取文档切片 */
  getChunks: (id: string) => api.get(`/documents/${id}/chunks`),

  /** 预览文档内容 */
  preview: (id: string) => api.get(`/documents/${id}/preview`),

  /** 获取文档原始内容（用于预览） */
  getContent: (id: string) =>
    api.get(`/documents/${id}/content`, { responseType: 'blob' }),

  /** 删除文档 */
  delete: (id: string) => api.delete(`/documents/${id}`),

  /** 批量删除 */
  batchDelete: (ids: string[]) =>
    api.post('/documents/batch-delete', { ids })
}

// ═══════════════════════════════════════════════════════════════════
// 对话 API
// ═══════════════════════════════════════════════════════════════════

// ═══════════════════════════════════════════════════════════════════
// SSE 流式工具（契约 KB-OPT-003 v1.0）
// ═══════════════════════════════════════════════════════════════════

export interface StreamHandlers {
  onStart?: (data: { messageId: string; sessionId: string }) => void
  onSources?: (data: { sources: Array<Record<string, unknown>> }) => void
  onChunk?: (text: string) => void
  onDone?: (data: Record<string, unknown>) => void
  onError?: (code: string, message: string) => void
}

function streamFetch(path: string, body: Record<string, unknown>, signal?: AbortSignal): Promise<Response> {
  return fetch(`${API_BASE_URL}${path}`, {
    method: 'POST',
    signal,
    headers: {
      'Content-Type': 'application/json',
      Accept: 'text/event-stream',
      Authorization: `Bearer ${localStorage.getItem('accessToken') || ''}`
    },
    body: JSON.stringify(body)
  })
}

/**
 * 解析 text/event-stream 响应；按 event: / data: 分组，处理粘包与跨块缓冲。
 * 调用方传入 AbortSignal，abort() 可中断请求并停止生成。
 */
export async function streamChat(
  response: Response,
  handlers: StreamHandlers,
  signal?: AbortSignal
): Promise<void> {
  const reader = response.body?.getReader()
  if (!reader) {
    handlers.onError?.('NO_STREAM', '无法读取响应流')
    return
  }
  const decoder = new TextDecoder()
  let buffer = ''
  let currentEvent = 'chunk'
  let dataLines: string[] = []

  const dispatch = () => {
    const raw = dataLines.join('\n').trim()
    dataLines = []
    if (!raw) return
    let payload: Record<string, unknown> = {}
    try { payload = JSON.parse(raw) } catch { /* 兼容旧服务纯文本 */ }
    switch (currentEvent) {
      case 'start': handlers.onStart?.(payload as { messageId: string; sessionId: string }); break
      case 'sources': handlers.onSources?.(payload as { sources: Array<Record<string, unknown>> }); break
      case 'chunk': handlers.onChunk?.(typeof payload.text === 'string' ? payload.text : raw); break
      case 'done': handlers.onDone?.(payload); break
      case 'error': handlers.onError?.(String(payload.code || 'STREAM_ERROR'), String(payload.message || '生成失败')); break
    }
  }

  while (true) {
    const { done, value } = await reader.read()
    if (done) break
    buffer += decoder.decode(value, { stream: true })
    const blocks = buffer.split('\n\n')
    buffer = blocks.pop() || ''
    for (const block of blocks) {
      for (const line of block.split(/\r?\n/)) {
        if (line.startsWith('event:')) {
          dispatch()
          currentEvent = line.slice(6).trim() || 'chunk'
        } else if (line.startsWith('data:')) {
          dataLines.push(line.slice(5).trimStart())
        }
      }
      dispatch()
    }
  }
  dispatch()
}

export const chatApi = {
  /** 创建会话 */
  createSession: (knowledgeBaseId: string, title?: string) =>
    api.post('/chat/session', { knowledgeBaseId, title }),

  /** 获取知识库的会话列表 */
  getSessions: (knowledgeBaseId: string) =>
    api.get(`/chat/sessions?knowledgeBaseId=${knowledgeBaseId}`),

  /** 获取会话消息历史 */
  getHistory: (sessionId: string) =>
    api.get(`/chat/session/${sessionId}/history`),

  /** 获取会话消息历史（别名，兼容旧代码） */
  getSessionHistory: (sessionId: string) =>
    api.get(`/chat/session/${sessionId}/history`),

  /** 知识问答 */
  query: (sessionId: string, question: string) =>
    api.post('/chat/query', { sessionId, question }),

  /** 流式知识问答（SSE）：返回 fetch 响应，由 streamChat 统一解析 */
  streamQuery: (sessionId: string, question: string, signal?: AbortSignal) =>
    streamFetch('/chat/stream-query', { sessionId, question }, signal),

  /** 删除会话 */
  deleteSession: (sessionId: string) =>
    api.delete(`/chat/session/${sessionId}`),

  /**
   * 多知识库联合问答（SSE 流式）
   * @param knowledgeBaseIds 知识库ID列表
   * @param question 问题
   * @returns 返回 SSE 流响应
   */
  multiKbQuery: (knowledgeBaseIds: string[], question: string, signal?: AbortSignal) =>
    streamFetch('/chat/multi-kb-query', { knowledgeBaseIds, question }, signal),
}

// ═══════════════════════════════════════════════════════════════════
// 统计 API
// ═══════════════════════════════════════════════════════════════════
export const statisticsApi = {
  /** 获取统计概览 */
  getOverview: (start?: string, end?: string) => {
    const params: Record<string, string> = {}
    if (start) params.start = start
    if (end) params.end = end
    return api.get('/statistics/overview', { params })
  },

  /** 获取未解答问题列表 */
  getUnanswered: (start?: string, end?: string) => {
    const params: Record<string, string> = {}
    if (start) params.start = start
    if (end) params.end = end
    return api.get('/statistics/unanswered', { params })
  }
}

// ═══════════════════════════════════════════════════════════════════
// 导出 API
// ═══════════════════════════════════════════════════════════════════
export const exportApi = {
  /**
   * 导出单个会话
   * @param sessionId 会话ID
   * @param format 格式：markdown, json, csv
   * @param filename 下载文件名
   */
  exportSession: async (sessionId: string, format: string, filename?: string) => {
    const response = await api.post(
      `/export/session/${sessionId}?format=${format}&includeMetadata=true`,
      {},
      { responseType: 'blob' }
    )

    const blob = new Blob([response as BlobPart])
    const url = window.URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = url
    link.download = filename || `session_${sessionId}.${format === 'markdown' ? 'md' : format}`
    document.body.appendChild(link)
    link.click()
    document.body.removeChild(link)
    window.URL.revokeObjectURL(url)
  },

  /**
   * 批量导出会话
   * @param sessionIds 会话ID列表
   * @param format 格式：json, markdown
   */
  batchExport: async (sessionIds: string[], format: string) => {
    const response = await api.post(
      '/export/batch',
      { sessionIds, format },
      { responseType: 'blob' }
    )

    const blob = new Blob([response as BlobPart])
    const url = window.URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = url
    link.download = `sessions_${Date.now()}.${format === 'markdown' ? 'md' : format}`
    document.body.appendChild(link)
    link.click()
    document.body.removeChild(link)
    window.URL.revokeObjectURL(url)
  },

  /**
   * 获取支持的导出格式
   */
  getFormats: () => api.get<string[]>('/export/formats')
}

// ═══════════════════════════════════════════════════════════════════
// 个人信息 API
// ═══════════════════════════════════════════════════════════════════
export const profileApi = {
  /** 获取当前用户信息 */
  getProfile: () => api.get('/profile'),

  /** 更新个人信息 */
  updateProfile: (data: { username?: string; email?: string }) =>
    api.put('/profile', data),

  /** 修改密码 */
  changePassword: (data: { oldPassword: string; newPassword: string }) =>
    api.put('/profile/password', data),

  /** 获取用户统计 */
  getStats: () => api.get('/profile/stats')
}

// ═══════════════════════════════════════════════════════════════════
// 推荐 API
// ═══════════════════════════════════════════════════════════════════
export const recommendationApi = {
  /** 获取热门文档推荐 */
  getHot: (kbId: string, limit = 5) =>
    api.get(`/recommendations/hot?kbId=${kbId}&limit=${limit}`),

  /** 获取相关文档推荐 */
  getRelated: (docId: string, limit = 5) =>
    api.get(`/recommendations/related?docId=${docId}&limit=${limit}`),

  /** 获取个性化推荐 */
  getPersonalized: (limit = 5) =>
    api.get(`/recommendations/personalized?limit=${limit}`),

  /** 获取全局热门 */
  getGlobalHot: (limit = 5) =>
    api.get(`/recommendations/global-hot?limit=${limit}`),

  /** 获取搜索推荐 */
  getSearchRecommendations: (kbId: string, query: string, limit = 5) =>
    api.get(`/recommendations/search?kbId=${kbId}&query=${encodeURIComponent(query)}&limit=${limit}`)
}

// ─── 导出 Axios 实例（用于特殊需求如文件下载）───────────────────
export { api }

// ═══════════════════════════════════════════════════════════════════
// 模型配置 API：status 任意登录用户可读；其余仅 ADMIN
// ═══════════════════════════════════════════════════════════════════
export const modelConfigApi = {
  status: () => api.get('/model-config/status'),
  get: () => api.get('/admin/model-config'),
  update: (config: Record<string, unknown>) => api.put('/admin/model-config', config),
  test: (type: 'llm' | 'embedding') => api.post('/admin/model-config/test', { type })
}
