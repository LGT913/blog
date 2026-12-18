import request from './request'

/**
 * 评论 API
 */
const commentApi = {
  /**
   * 创建评论（需登录）
   * @param {number} articleId
   * @param {string} content
   * @param {number|null} [parentId]
   * @returns {Promise<import('../types').Comment>}
   */
  create: (articleId, content, parentId) => {
    let url = `/api/comment/create?articleId=${articleId}&content=${encodeURIComponent(content)}`
    if (parentId != null) url += `&parentId=${parentId}`
    return request.post(url)
  },

  /**
   * 获取文章评论列表
   * @param {number} articleId
   * @returns {Promise<import('../types').Comment[]>}
   */
  getByArticle: (articleId) => request.get(`/api/comment/article/${articleId}`),

  /**
   * 评论分页
   * @param {number} articleId
   * @param {{ sort?: 'LATEST'|'HOT', page?: number, size?: number }} params
   */
  page: (articleId, params = {}) => request.get(`/api/comment/article/${articleId}/page`, { params }),

  /** 我的评论（含审核状态与拒绝原因） */
  mine: (page = 0, size = 20) => request.get('/api/comment/my', { params: { page, size } }),

  /**
   * 文章作者：自己文章下的评论
   * @param {{ status?: string, page?: number, size?: number }} params
   */
  authoredPage: (params = {}) => request.get('/api/comment/authored/page', { params }),

  /** 评论点赞切换 */
  toggleLike: (id) => request.post(`/api/comment/${id}/like`),

  /** 举报评论 */
  report: (id, data) => request.post(`/api/comment/${id}/report`, data),

  /**
   * 删除评论（评论者本人 / 文章作者 / 管理员）
   * @param {number} id
   * @param {string} [reason]
   */
  delete: (id, reason) => request.delete(`/api/comment/delete/${id}`, { params: { reason } }),

  /**
   * 删除文章所有评论（文章作者 / 管理员）
   * @param {number} articleId
   */
  deleteByArticle: (articleId) => request.delete(`/api/comment/article/${articleId}`)
}

export default commentApi
