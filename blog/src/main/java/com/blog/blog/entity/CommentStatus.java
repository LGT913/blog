package com.blog.blog.entity;

/**
 * 评论状态
 * 历史数据迁移时默认 APPROVED，避免上线后旧评论不可见
 */
public enum CommentStatus {
    /** 待审核，仅评论者本人与管理员可见 */
    PENDING,
    /** 审核通过，公开展示 */
    APPROVED,
    /** 审核拒绝，仅评论者本人与管理员可见 */
    REJECTED,
    /** 已删除，不公开展示 */
    DELETED
}
