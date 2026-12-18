package com.blog.blog.entity;

/**
 * 文章操作类型（用于操作审计）
 */
public enum ArticleOperationType {
    /** 创建并发布 */
    CREATE,
    /** 保存草稿（新建或更新） */
    DRAFT_SAVE,
    /** 更新已发布文章内容 */
    UPDATE,
    /** 发布 */
    PUBLISH,
    /** 下架 */
    OFFLINE,
    /** 设置定时发布 */
    SCHEDULE,
    /** 取消定时发布 */
    CANCEL_SCHEDULE,
    /** 定时任务自动发布 */
    AUTO_PUBLISH,
    /** 人工重试定时发布 */
    RETRY_PUBLISH,
    /** 移入回收站（软删除） */
    DELETE,
    /** 从回收站恢复 */
    RESTORE,
    /** 彻底删除 */
    PERMANENT_DELETE
}
