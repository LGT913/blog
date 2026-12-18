import request from './request'

/**
 * 文章 API
 */
const articleApi = {
  /**
   * 创建并发布文章（需登录）
   * @param {{ title: string, content: string, categoryId: string }} data
   * @returns {Promise<import('../types').Article>}
   */
  create: (data) => request.post('/api/article/create', data),

  /**
   * 新建草稿（需登录）
   * @param {{ title: string, content: string, categoryId: string }} data
   * @returns {Promise<import('../types').Article>}
   */
  saveNewDraft: (data) => request.post('/api/article/draft', data),

  /**
   * 更新草稿（含自动保存）
   * @param {number} id
   * @param {{ title: string, content: string, categoryId: string }} data
   * @returns {Promise<import('../types').Article>}
   */
  updateDraft: (id, data) => request.put(`/api/article/draft/${id}`, data),

  /**
   * 编辑页回显（作者/管理员，可含草稿、下架文章）
   * @param {number} id
   * @returns {Promise<import('../types').Article>}
   */
  getManageable: (id) => request.get(`/api/article/manage/${id}`),

  /**
   * 获取文章详情
   * @param {number} id
   * @returns {Promise<import('../types').Article>}
   */
  get: (id) => request.get(`/api/article/${id}`),

  /**
   * 文章列表（分页，page 从 0 开始）
   * @param {number} [page=0]
   * @param {number} [size=10]
   * @param {string} [categoryId]
   * @param {string} [keyword]
   * @returns {Promise<import('../types').PageResult<import('../types').Article>>}
   */
  list: (page = 0, size = 10, categoryId = '', keyword = '') => {
    const params = { page, size }
    if (categoryId) params.categoryId = categoryId
    if (keyword) params.keyword = keyword
    return request.get('/api/article/list', { params })
  },

  /**
   * 获取某用户的公开文章列表
   * @param {number} userId
   * @returns {Promise<import('../types').Article[]>}
   */
  getUserArticles: (userId) => request.get(`/api/article/user/${userId}`),

  /**
   * 我的文章（status 为空表示全部，不含回收站）
   * @param {string} [status] DRAFT | PUBLISHED | OFFLINE
   * @returns {Promise<import('../types').Article[]>}
   */
  mine: (status = '') => request.get('/api/article/mine', { params: status ? { status } : {} }),

  /**
   * 我的回收站
   * @returns {Promise<import('../types').Article[]>}
   */
  recycle: () => request.get('/api/article/recycle'),

  /**
   * 更新文章内容（已发布文章保存修改）
   * @param {number} id
   * @param {{ title: string, content: string, categoryId: string }} data
   * @returns {Promise<import('../types').Article>}
   */
  update: (id, data) => request.put(`/api/article/update/${id}`, data),

  /**
   * 发布文章（草稿/已下架 → 已发布）
   * @param {number} id
   * @returns {Promise<import('../types').Article>}
   */
  publish: (id) => request.put(`/api/article/publish/${id}`),

  /**
   * 下架文章
   * @param {number} id
   * @returns {Promise<import('../types').Article>}
   */
  offline: (id) => request.put(`/api/article/offline/${id}`),

  /**
   * 设置定时发布（仅草稿）
   * @param {number} id
   * @param {string} publishTime ISO 时间字符串，如 2026-12-20T09:30:00
   * @returns {Promise<import('../types').Article>}
   */
  schedule: (id, publishTime) =>
    request.put(`/api/article/schedule/${id}`, null, { params: { publishTime } }),

  /**
   * 取消定时发布
   * @param {number} id
   * @returns {Promise<import('../types').Article>}
   */
  cancelSchedule: (id) => request.delete(`/api/article/schedule/${id}`),

  /**
   * 人工重试定时发布（作者/管理员，仅已到期的草稿）
   * @param {number} id
   * @returns {Promise<import('../types').Article>}
   */
  retrySchedule: (id) => request.post(`/api/article/schedule/retry/${id}`),

  /**
   * 人工补偿：批量重试所有失败的定时文章（管理员）
   * @returns {Promise<number>} 成功篇数
   */
  retryAllScheduled: () => request.post('/api/article/schedule/retry-all'),

  /**
   * 删除文章（软删除，移入回收站）
   * @param {number} id
   * @returns {Promise<string>}
   */
  delete: (id) => request.delete(`/api/article/delete/${id}`),

  /**
   * 从回收站恢复（恢复为草稿）
   * @param {number} id
   * @returns {Promise<import('../types').Article>}
   */
  restore: (id) => request.put(`/api/article/restore/${id}`),

  /**
   * 彻底删除回收站中的文章
   * @param {number} id
   * @returns {Promise<string>}
   */
  permanentDelete: (id) => request.delete(`/api/article/permanent/${id}`),

  /**
   * 管理员文章列表（分页）
   * @param {{ page?: number, size?: number, status?: string, deleted?: boolean, keyword?: string }} params
   * @returns {Promise<import('../types').PageResult<import('../types').Article>>}
   */
  adminPage: (params = {}) => request.get('/api/article/admin/page', { params }),

  /**
   * 定时发布失败清单（管理员）
   * @returns {Promise<import('../types').Article[]>}
   */
  failedScheduled: () => request.get('/api/article/schedule/failed'),

  /**
   * 操作日志查询（管理员，分页）
   * @param {{ articleId?: number, operatorId?: number, page?: number, size?: number }} params
   * @returns {Promise<object>}
   */
  logs: (params = {}) => request.get('/api/article/logs', { params }),

  /**
   * 浏览量排行
   * @returns {Promise<import('../types').Article[]>}
   */
  rankingByViews: () => request.get('/api/article/ranking/views'),
  /**
   * 最新文章排行
   * @returns {Promise<import('../types').Article[]>}
   */
  rankingByLatest: () => request.get('/api/article/ranking/latest'),

  /**
   * 文章搜索（分页，page 从 0 开始）
   * @param {string} keyword
   * @param {number} [page=0]
   * @param {number} [size=10]
   * @returns {Promise<import('../types').PageResult<import('../types').Article>>}
   */
  search: (keyword, page = 0, size = 10) =>
    request.get('/api/article/search', { params: { keyword, page, size } })
}

export default articleApi
