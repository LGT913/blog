import request from './request'

/**
 * 举报与内容治理 API
 */
const reportApi = {
  /**
   * 提交举报（文章 / 评论 / 用户）
   * @param {{ targetType: string, targetId: number, reason: string, evidence?: string }} data
   */
  create: (data) => request.post('/api/report', data),

  /** 举报分页（ADMIN） */
  page: (params = {}) => request.get('/api/report/admin/page', { params }),

  /** 处理举报（ADMIN） */
  handle: (id, data) => request.put(`/api/report/admin/${id}/handle`, data)
}

export default reportApi
