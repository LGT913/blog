package com.blog.blog.entity;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Entity
@Table(name="comment", indexes = {
        @Index(name = "idx_comment_article", columnList = "article_id, status, create_time"),
        @Index(name = "idx_comment_user", columnList = "user_id, create_time")
})
public class Comment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable=false)
    private Long articleId;

    @Column(nullable=false)
    private Long userId;

    @Column(nullable=false)
    private String content;

    @Column(name="parent_id",nullable=true)
    private Long parentId;

    @Column(nullable=false)
    private LocalDateTime createTime;

    /** 审核状态；历史数据默认 APPROVED，避免上线后旧评论不可见 */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, columnDefinition = "varchar(20) default 'APPROVED'")
    private CommentStatus status = CommentStatus.APPROVED;

    /** 是否置顶（仅文章作者与管理员可设置） */
    @Column(nullable = false, columnDefinition = "tinyint(1) default 0")
    private Boolean pinned = false;

    @Column(nullable = false, columnDefinition = "int default 0")
    private Integer likeCount = 0;

    /** 审核拒绝 / 违规原因 */
    @Column(length = 500)
    private String reviewReason;

    private Long reviewedBy;

    private LocalDateTime reviewTime;

    /** 删除原因与操作人，保留处理记录 */
    @Column(length = 500)
    private String deleteReason;

    private Long deletedBy;

    /** 评论者昵称（非数据库字段，查询时批量填充，用于前端展示） */
    @Transient
    private String username;

    /** 所属文章标题（非数据库字段，我的评论列表使用） */
    @Transient
    private String articleTitle;

    /** 回复数量（非数据库字段，最热排序/展示使用） */
    @Transient
    private Integer replyCount;

    /** 当前登录用户是否已点赞（非数据库字段） */
    @Transient
    private Boolean liked;
}
