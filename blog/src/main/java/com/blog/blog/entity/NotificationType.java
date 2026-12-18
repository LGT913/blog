package com.blog.blog.entity;

/**
 * 个人通知类型
 * 与全局公告（Notice）区分：公告面向全站，通知面向单个用户
 */
public enum NotificationType {
    /** 文章收到新评论 */
    COMMENT,
    /** 评论收到回复 */
    REPLY,
    /** 文章收到点赞 */
    LIKE,
    /** 系统消息 / 公告提醒 / 违规警告 */
    SYSTEM
}
