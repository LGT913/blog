package com.blog.blog.entity;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 文章操作日志（审计）
 * 记录谁在什么时间对哪篇文章做了什么操作，以及状态变化。
 * 仅追加，不提供修改/删除接口。
 */
@Data
@Entity
@Table(name = "article_operation_log", indexes = {
        @Index(name = "idx_oplog_article", columnList = "article_id"),
        @Index(name = "idx_oplog_operator", columnList = "operator_id"),
        @Index(name = "idx_oplog_time", columnList = "create_time")
})
public class ArticleOperationLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 被操作的文章 ID（彻底删除后仍保留该 ID 用于追溯） */
    @Column(nullable = false)
    private Long articleId;

    /** 操作人 ID；定时任务等系统行为为 null */
    private Long operatorId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ArticleOperationType action;

    /** 操作前状态，创建时为 null */
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private ArticleStatus fromStatus;

    /** 操作后状态，彻底删除时为 null */
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private ArticleStatus toStatus;

    /** 补充说明，例如失败原因、定时时间、恢复前的删除时间 */
    @Column(length = 500)
    private String detail;

    /** 请求 IP；系统内部调用为空 */
    @Column(length = 64)
    private String ip;

    @Column(nullable = false)
    private LocalDateTime createTime;
}
