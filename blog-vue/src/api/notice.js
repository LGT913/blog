import request from './request'

/**
 * 公告 API
 * 公告面向全站；个人已读提醒由通知中心承载
 */
const noticeApi = {
  /**
   * 公开公告列表（仅已发布且在生效期内）
   * @returns {Promise<import('../types').Notice[]>}
   */
  list: () => request.get('/api/notice/list'),

  publicList: () => request.get('/api/notice/public'),

  detail: (id) => request.get(`/api/notice/detail/${id}`),

  /** 全部公告（ADMIN） */
  adminList: () => request.get('/api/notice/admin/list'),

  adminPage: (page = 0, size = 20) => request.get('/api/notice/admin/page', { params: { page, size } }),

  /**
   * 创建公告（ADMIN）
   * @param {{ title: string, content: string, status?: string, effectiveTime?: string, expireTime?: string, pinned?: boolean, sortOrder?: number }} data
   */
  create: (data) => request.post('/api/notice/create', data),

  update: (id, data) => request.put(`/api/notice/update/${id}`, data),

  publish: (id) => request.put(`/api/notice/publish/${id}`),

  offline: (id) => request.put(`/api/notice/offline/${id}`),

  delete: (id) => request.delete(`/api/notice/delete/${id}`)
}

export default noticeApi
