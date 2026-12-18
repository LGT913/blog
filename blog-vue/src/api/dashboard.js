import request from './request'

/**
 * 管理看板 API
 */
const dashboardApi = {
  stats: () => request.get('/api/admin/dashboard/stats')
}

export default dashboardApi
