package com.blog.blog.service;

import com.blog.blog.entity.Notice;
import com.blog.blog.vo.PageResult;

import java.util.List;

public interface NoticeService {

    /** 首页/公告列表：仅已发布且在生效期内的公告 */
    List<Notice> getPublicNotices();

    /** 公告详情：非公开公告按不存在处理 */
    Notice getPublicNotice(Long id);

    // 管理端
    List<Notice> getAllNotices();

    PageResult<Notice> getAdminPage(int page, int size);

    Notice createNotice(Notice request, Long operatorId);

    Notice updateNotice(Long id, Notice request);

    /** 发布公告：状态置为 PUBLISHED，并向启用用户下发系统通知 */
    Notice publish(Long id, Long operatorId);

    Notice offline(Long id);

    void deleteNotice(Long id);
}
