import { api } from './index'

/**
 * 统计 API
 */
export const statisticsApi = {
  /**
   * 获取统计概览
   */
  getOverview: (start?: string, end?: string) => {
    const params: Record<string, string> = {}
    if (start) params.start = start
    if (end) params.end = end
    return api.get('/statistics/overview', params)
  },

  /**
   * 获取未解答问题列表
   */
  getUnanswered: (start?: string, end?: string) => {
    const params: Record<string, string> = {}
    if (start) params.start = start
    if (end) params.end = end
    return api.get('/statistics/unanswered', params)
  }
}
