import request from './request'

/**
 * 管理端评论审核 API
 * 管理员可处理全站评论；文章作者可审核自己文章下的评论
 */
const adminCommentApi = {
  /**
   * 评论分页
   * @param {{ status?: string, articleId?: number, keyword?: string, page?: number, size?: number }} params
   */
  page: (params = {}) => request.get('/api/admin/comment/page', { params }),

  approve: (id) => request.put(`/api/admin/comment/${id}/approve`),

  reject: (id, reason) => request.put(`/api/admin/comment/${id}/reject`, null, { params: { reason } }),

  pin: (id, pinned) => request.put(`/api/admin/comment/${id}/pin`, null, { params: { pinned } }),

  remove: (id, reason) => request.delete(`/api/admin/comment/${id}`, { params: { reason } })
}

export default adminCommentApi
