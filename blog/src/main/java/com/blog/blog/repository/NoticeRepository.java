package com.blog.blog.repository;

import com.blog.blog.entity.AnnouncementStatus;
import com.blog.blog.entity.Notice;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface NoticeRepository extends JpaRepository<Notice, Long> {

    // 查询所有公告，按创建时间倒序排列（管理端使用）
    List<Notice> findAllByOrderByCreateTimeDesc();

    Page<Notice> findAllByOrderByPinnedDescSortOrderDescCreateTimeDesc(Pageable pageable);

    long countByStatus(AnnouncementStatus status);

    /**
     * 公开公告：已发布 + 已到生效时间 + 未过期
     * 排序：置顶优先 → 排序值大的优先 → 最新发布优先
     */
    @Query("SELECT n FROM Notice n WHERE n.status = :status " +
           "AND (n.effectiveTime IS NULL OR n.effectiveTime <= :now) " +
           "AND (n.expireTime IS NULL OR n.expireTime > :now) " +
           "ORDER BY n.pinned DESC, n.sortOrder DESC, n.createTime DESC")
    List<Notice> findPublicNotices(@Param("status") AnnouncementStatus status,
                                   @Param("now") LocalDateTime now);
}
