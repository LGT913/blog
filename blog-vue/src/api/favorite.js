import request from './request'

/**
 * 收藏 API
 */
const favoriteApi = {
  add: (articleId) => request.post(`/api/favorite/${articleId}`),

  remove: (articleId) => request.delete(`/api/favorite/${articleId}`),

  status: (articleId) => request.get(`/api/favorite/${articleId}/status`),

  my: (page = 0, size = 10) => request.get('/api/favorite/my', { params: { page, size } })
}

export default favoriteApi
