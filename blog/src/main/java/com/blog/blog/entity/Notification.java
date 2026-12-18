package com.blog.blog.entity;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 个人通知
 * 持久化存储，WebSocket 只负责实时提醒，刷新后仍可从数据库恢复
 */
@Data
@Entity
@Table(name = "notification", indexes = {
        @Index(name = "idx_notification_recipient", columnList = "recipient_user_id, status, create_time"),
        @Index(name = "idx_notification_type", columnList = "recipient_user_id, type, create_time")
})
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 接收者 */
    @Column(name = "recipient_user_id", nullable = false)
    private Long recipientUserId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private NotificationType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, columnDefinition = "varchar(20) default 'UNREAD'")
    private NotificationStatus status = NotificationStatus.UNREAD;

    @Column(nullable = false, length = 100)
    private String title;

    @Column(length = 500)
    private String content;

    /** 跳转目标类型：ARTICLE / COMMENT / ANNOUNCEMENT */
    @Column(name = "target_type", length = 20)
    private String targetType;

    @Column(name = "target_id")
    private Long targetId;

    /** 触发通知的用户（系统消息为空） */
    @Column(name = "actor_user_id")
    private Long actorUserId;

    @Column(name = "create_time", nullable = false)
    private LocalDateTime createTime;

    @Column(name = "read_time")
    private LocalDateTime readTime;
}
