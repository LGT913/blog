package com.blog.blog.entity;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 全站公告
 * 注意：公告是面向所有用户的内容，个人已读状态由 notification 承载，
 * 不要在本表增加针对单个用户的字段。
 */
@Data
@Entity
@Table(name = "notice", indexes = {
        @Index(name = "idx_notice_public", columnList = "status, pinned, create_time")
})
public class Notice {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String title;

    @Column(nullable = false)
    private String content;

    @Column(nullable = false)
    private LocalDateTime createTime;

    @Column(nullable = false)
    private LocalDateTime updateTime;

    /** 公告状态；历史数据默认 PUBLISHED，保证升级后原有公告仍可展示 */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, columnDefinition = "varchar(20) default 'PUBLISHED'")
    private AnnouncementStatus status = AnnouncementStatus.PUBLISHED;

    /** 生效时间，为空表示立即生效 */
    private LocalDateTime effectiveTime;

    /** 失效时间，为空表示长期有效 */
    private LocalDateTime expireTime;

    @Column(nullable = false, columnDefinition = "tinyint(1) default 0")
    private Boolean pinned = false;

    @Column(nullable = false, columnDefinition = "int default 0")
    private Integer sortOrder = 0;

    /** 发布人（管理员） */
    private Long createdBy;
}
