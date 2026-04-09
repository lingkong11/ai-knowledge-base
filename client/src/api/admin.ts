/**
 * Admin 管理后台 API 封装
 */
import { api } from './index'

/**
 * 系统统计
 */
export function getStats() {
  return api.get('/admin/stats')
}

/**
 * 分页用户列表
 */
export function getUsers(params: { page?: number; size?: number; keyword?: string; query?: string } = {}) {
  const searchParams = new URLSearchParams({
    page: String(params.page ?? 0),
    size: String(params.size ?? 10)
  })
  if (params.keyword) searchParams.append('keyword', params.keyword)
  if (params.query) searchParams.append('query', params.query)
  return api.get(`/admin/users?${searchParams}`)
}

/**
 * 获取用户详情
 */
export function getUserById(id: string) {
  return api.get(`/admin/users/${id}`)
}

/**
 * 设置用户状态（启用/禁用）
 */
export function setUserStatus(id: string, disabled: boolean) {
  return api.put(`/admin/users/${id}/status`, { disabled })
}

/**
 * 删除用户
 */
export function deleteUser(id: string) {
  return api.delete(`/admin/users/${id}`)
}

/**
 * 分页知识库列表（Admin视角）
 */
export function getAllKnowledgeBases(page = 0, size = 10, keyword?: string) {
  const params = new URLSearchParams({ page: String(page), size: String(size) })
  if (keyword) params.append('keyword', keyword)
  return api.get(`/admin/knowledge?${params}`)
}

/**
 * 强制删除知识库
 */
export function forceDeleteKb(id: string) {
  return api.delete(`/admin/knowledge/${id}`)
}

/**
 * 操作日志
 */
export interface LogQuery {
  page?: number
  size?: number
  userId?: string
  resourceType?: string
  startTime?: string
  endTime?: string
}

export function getLogs(query: LogQuery = {}) {
  const params = new URLSearchParams()
  params.set('page', String(query.page ?? 0))
  params.set('size', String(query.size ?? 20))
  if (query.userId) params.set('userId', query.userId)
  if (query.resourceType) params.set('resourceType', query.resourceType)
  if (query.startTime) params.set('startTime', query.startTime)
  if (query.endTime) params.set('endTime', query.endTime)
  return api.get(`/admin/logs?${params}`)
}
