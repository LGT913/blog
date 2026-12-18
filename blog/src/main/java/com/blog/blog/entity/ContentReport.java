package com.blog.blog.entity;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 内容举报记录
 * 文章、评论、用户共用一张表，通过 targetType + targetId 定位被举报对象
 */
@Data
@Entity
@Table(name = "content_report", indexes = {
        @Index(name = "idx_report_target", columnList = "target_type, target_id, status"),
        @Index(name = "idx_report_status", columnList = "status, create_time")
})
public class ContentReport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "reporter_user_id", nullable = false)
    private Long reporterUserId;

    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", nullable = false, length = 20)
    private ReportTargetType targetType;

    @Column(name = "target_id", nullable = false)
    private Long targetId;

    @Column(nullable = false, length = 500)
    private String reason;

    @Column(length = 1000)
    private String evidence;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, columnDefinition = "varchar(20) default 'PENDING'")
    private ReportStatus status = ReportStatus.PENDING;

    @Column(name = "handler_user_id")
    private Long handlerUserId;

    @Enumerated(EnumType.STRING)
    @Column(name = "handle_action", length = 30)
    private ReportHandleAction handleAction;

    @Column(name = "handle_reason", length = 500)
    private String handleReason;

    @Column(name = "create_time", nullable = false)
    private LocalDateTime createTime;

    @Column(name = "handle_time")
    private LocalDateTime handleTime;
}
