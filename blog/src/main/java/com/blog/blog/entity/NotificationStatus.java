package com.blog.blog.entity;

/**
 * 通知状态：删除采用状态标记，保证未读统计与审计稳定
 */
public enum NotificationStatus {
    UNREAD,
    READ,
    DELETED
}
