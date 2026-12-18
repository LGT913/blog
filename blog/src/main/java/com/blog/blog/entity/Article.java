package com.blog.blog.entity;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Entity
@Table(name="article")
public class Article {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable=false)
    private String title;

    @Lob
    private String content;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false)
    private String categoryId;

    @Column(nullable = false)
    private LocalDateTime createTime;

    @Column(nullable=false)
    private LocalDateTime updateTime;

    @Column(name="summary",length=1000)
    private String summary;

    /** 文章状态：草稿 / 已发布 / 已下架 */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, columnDefinition = "varchar(20) default 'PUBLISHED'")
    private ArticleStatus status = ArticleStatus.PUBLISHED;

    /** 软删除标记，进入回收站后为 true */
    @Column(nullable = false, columnDefinition = "tinyint(1) default 0")
    private Boolean deleted = false;

    /** 进入回收站的时间 */
    private LocalDateTime deletedTime;

    /** 定时发布时间，仅草稿状态下有效；发布/下架/恢复/软删除时必须清空 */
    private LocalDateTime scheduledPublishTime;

    /** 定时发布失败重试次数，达到上限后停止自动重试，等待人工补偿 */
    @Column(columnDefinition = "int default 0")
    private Integer scheduleRetryCount = 0;

    /** 定时发布下次可重试时间（指数退避），为空表示立即可重试 */
    private LocalDateTime scheduleNextRetryTime;

    /** 定时发布最近一次失败原因，供作者/管理员排查 */
    @Column(length = 500)
    private String scheduleLastError;

    /** 实际发布时间；公开列表按 COALESCE(publishTime, createTime) 排序，兼容历史数据 */
    private LocalDateTime publishTime;

    /** 乐观锁版本号：条件更新（定时发布）时防止“取消预约后仍被发布” */
    @Version
    @Column(nullable = false, columnDefinition = "int default 0")
    private Integer version = 0;

    @Column(columnDefinition = "int default 0")
    private Integer viewCount = 0;

    @Column(columnDefinition = "int default 0")
    private Integer likeCount = 0;

    /** 作者昵称（非数据库字段，查询时批量填充，用于前端展示） */
    @Transient
    private String authorName;
}
