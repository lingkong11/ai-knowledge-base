import axios from 'axios'

const api = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || '/api',
  timeout: 60000,
  headers: {
    'Content-Type': 'application/json'
  }
})

// 请求拦截器
api.interceptors.request.use(
  (config) => {
    return config
  },
  (error) => {
    return Promise.reject(error)
  }
)

// 响应拦截器
api.interceptors.response.use(
  (response) => {
    return response.data
  },
  (error) => {
    const message = error.response?.data?.message || error.message || '请求失败'
    console.error('[API Error]', message)
    return Promise.reject(new Error(message))
  }
)

// ============ 知识库 API ============
export const knowledgeApi = {
  // 获取所有知识库
  getAll: () => api.get('/knowledge'),
  
  // 获取活跃知识库
  getActive: () => api.get('/knowledge/active'),
  
  // 获取知识库详情
  getById: (id) => api.get(`/knowledge/${id}`),
  
  // 创建知识库
  create: (data) => api.post('/knowledge', data),
  
  // 更新知识库
  update: (id, data) => api.put(`/knowledge/${id}`, data),
  
  // 删除知识库
  delete: (id) => api.delete(`/knowledge/${id}`)
}

// ============ 文档 API ============
export const documentApi = {
  // 上传文档
  upload: (knowledgeBaseId, file) => {
    const formData = new FormData()
    formData.append('knowledgeBaseId', knowledgeBaseId)
    formData.append('file', file)
    return api.post('/documents/upload', formData, {
      headers: { 'Content-Type': 'multipart/form-data' }
    })
  },
  
  // 获取文档列表
  getByKnowledgeBase: (knowledgeBaseId) => 
    api.get(`/documents?knowledgeBaseId=${knowledgeBaseId}`),
  
  // 获取文档详情
  getById: (id) => api.get(`/documents/${id}`),
  
  // 获取文档切片
  getChunks: (id) => api.get(`/documents/${id}/chunks`),
  
  // 删除文档
  delete: (id) => api.delete(`/documents/${id}`),
  
  // 批量删除
  batchDelete: (ids) => api.post('/documents/batch-delete', { ids })
}

// ============ 对话 API ============
export const chatApi = {
  // 创建会话
  createSession: (knowledgeBaseId, title) => 
    api.post('/chat/session', { knowledgeBaseId, title }),
  
  // 获取知识库的会话列表
  getSessions: (knowledgeBaseId) => 
    api.get(`/chat/sessions?knowledgeBaseId=${knowledgeBaseId}`),
  
  // 获取会话历史
  getSessionHistory: (sessionId) => 
    api.get(`/chat/session/${sessionId}/history`),
  
  // 知识问答
  query: (sessionId, question) => 
    api.post('/chat/query', { sessionId, question }),
  
  // 删除会话
  deleteSession: (sessionId) => 
    api.delete(`/chat/session/${sessionId}`)
}

export default api