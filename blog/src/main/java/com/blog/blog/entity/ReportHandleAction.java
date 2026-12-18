package com.blog.blog.entity;

/**
 * 举报处理动作
 * 处理结果与处理人、处理原因一起落库，便于追溯
 */
public enum ReportHandleAction {
    /** 驳回举报，内容保持不变 */
    DISMISS,
    /** 删除被举报内容（评论软删除 / 文章移入回收站） */
    DELETE_CONTENT,
    /** 隐藏被举报内容（文章下架 / 评论转入待审） */
    HIDE_CONTENT,
    /** 警告被举报用户，并下发系统通知 */
    WARN_USER,
    /** 封禁被举报用户账号 */
    BAN_USER
}
