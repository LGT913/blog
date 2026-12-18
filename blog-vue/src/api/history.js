import request from './request'

/**
 * 浏览历史 API
 * 同一文章仅保留一条记录，重复浏览更新时间
 */
const historyApi = {
  list: (page = 0, size = 10) => request.get('/api/user/history', { params: { page, size } }),

  remove: (articleId) => request.delete(`/api/user/history/${articleId}`),

  clear: () => request.delete('/api/user/history')
}

export default historyApi
