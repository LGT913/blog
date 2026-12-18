package com.blog.blog.repository;

import com.blog.blog.entity.ContentReport;
import com.blog.blog.entity.ReportStatus;
import com.blog.blog.entity.ReportTargetType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ContentReportRepository extends JpaRepository<ContentReport, Long> {

    long countByStatus(ReportStatus status);

    /** 同一用户对同一对象是否已有待处理举报，防止重复刷举报 */
    long countByReporterUserIdAndTargetTypeAndTargetIdAndStatus(Long reporterUserId,
                                                               ReportTargetType targetType,
                                                               Long targetId,
                                                               ReportStatus status);

    @Query(value = "SELECT r FROM ContentReport r WHERE (:status IS NULL OR r.status = :status) " +
                   "ORDER BY r.createTime DESC",
           countQuery = "SELECT COUNT(r) FROM ContentReport r WHERE (:status IS NULL OR r.status = :status)")
    Page<ContentReport> search(@Param("status") ReportStatus status, Pageable pageable);
}
