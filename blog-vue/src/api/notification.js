import request from './request'

/**
 * 个人通知 API
 * 通知以数据库为权威来源，页面刷新后可完整恢复
 */
const notificationApi = {
  /**
   * 通知分页
   * @param {{ type?: string, status?: string, page?: number, size?: number }} params
   */
  list: (params = {}) => request.get('/api/notification/list', { params }),

  /** 未读数量 */
  unreadCount: () => request.get('/api/notification/unread-count'),

  /** 单条已读 */
  read: (id) => request.put(`/api/notification/${id}/read`),

  /** 全部已读 */
  readAll: () => request.put('/api/notification/read-all'),

  /** 删除通知（状态标记） */
  remove: (id) => request.delete(`/api/notification/${id}`)
}

export default notificationApi
