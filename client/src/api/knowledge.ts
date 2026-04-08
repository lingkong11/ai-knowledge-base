/**
 * 知识库 + 分类 API 封装
 */
import { api } from './index'

// ═══════════════════════════════════════════════════════════════════
// 分类 API
// ═══════════════════════════════════════════════════════════════════
export const categoryApi = {
  list: () => api.get('/categories'),
  getById: (id: string) => api.get(`/categories/${id}`),
  create: (data: { name: string; parentId?: string; sortOrder?: number }) =>
    api.post('/categories', data),
  update: (id: string, data: { name: string; parentId?: string; sortOrder?: number }) =>
    api.put(`/categories/${id}`, data),
  delete: (id: string) => api.delete(`/categories/${id}`)
}

// ═══════════════════════════════════════════════════════════════════
// 知识库权限 API（KnowledgeBaseController中的权限管理端点）
// ═══════════════════════════════════════════════════════════════════
export const permissionApi = {
  /** 获取知识库的所有权限列表（属主） */
  list: (kbId: string) => api.get(`/knowledge/${kbId}/permissions`),
  /** 授予用户权限 */
  grant: (kbId: string, userId: string, permission: string) =>
    api.post(`/knowledge/${kbId}/permissions`, { userId, permission }),
  /** 撤销用户权限 */
  revoke: (kbId: string, userId: string) =>
    api.delete(`/knowledge/${kbId}/permissions/${userId}`)
}
