package com.blog.blog.service;

import com.blog.blog.entity.Notification;
import com.blog.blog.entity.NotificationStatus;
import com.blog.blog.entity.NotificationType;
import com.blog.blog.entity.User;
import com.blog.blog.repository.NotificationRepository;
import com.blog.blog.repository.UserRepository;
import com.blog.blog.vo.PageResult;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 个人通知服务
 * 通知先落库再谈推送：WebSocket/MQ 只用于实时提醒，刷新后仍以数据库为准
 */
@Service
@RequiredArgsConstructor
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    public static final String TARGET_ARTICLE = "ARTICLE";
    public static final String TARGET_COMMENT = "COMMENT";
    public static final String TARGET_ANNOUNCEMENT = "ANNOUNCEMENT";

    private static final int BATCH_SIZE = 500;
    private static final int CONTENT_PREVIEW_LENGTH = 80;

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;

    // ==================== 事件触发 ====================

    /** 文章收到新评论 */
    public void notifyComment(Long articleId, Long articleAuthorId, Long actorUserId, String commentContent) {
        if (articleAuthorId == null || articleAuthorId.equals(actorUserId)) return;
        String actor = nicknameOf(actorUserId);
        save(articleAuthorId, NotificationType.COMMENT,
                actor + " 评论了你的文章", preview(commentContent),
                TARGET_ARTICLE, articleId, actorUserId);
    }

    /** 评论收到回复 */
    public void notifyReply(Long articleId, Long parentAuthorId, Long actorUserId, String replyContent) {
        if (parentAuthorId == null || parentAuthorId.equals(actorUserId)) return;
        String actor = nicknameOf(actorUserId);
        save(parentAuthorId, NotificationType.REPLY,
                actor + " 回复了你的评论", preview(replyContent),
                TARGET_ARTICLE, articleId, actorUserId);
    }

    /** 文章收到点赞：同一触发者未读的点赞通知不重复堆积 */
    public void notifyLike(Long articleId, Long articleAuthorId, Long actorUserId) {
        if (articleAuthorId == null || articleAuthorId.equals(actorUserId)) return;
        long exists = notificationRepository.countByRecipientUserIdAndTypeAndTargetIdAndActorUserIdAndStatus(
                articleAuthorId, NotificationType.LIKE, articleId, actorUserId, NotificationStatus.UNREAD);
        if (exists > 0) return;
        save(articleAuthorId, NotificationType.LIKE,
                nicknameOf(actorUserId) + " 赞了你的文章", "你的文章收到了新的点赞",
                TARGET_ARTICLE, articleId, actorUserId);
    }

    /** 评论进入待审核，提醒文章作者处理 */
    public void notifyPendingComment(Long articleId, Long articleAuthorId, Long actorUserId, String commentContent) {
        if (articleAuthorId == null || articleAuthorId.equals(actorUserId)) return;
        save(articleAuthorId, NotificationType.COMMENT,
                "有新的待审核评论", preview(commentContent),
                TARGET_ARTICLE, articleId, actorUserId);
    }

    /** 系统消息：公告提醒、违规警告等 */
    public void notifySystem(Long recipientUserId, String title, String content,
                             String targetType, Long targetId) {
        if (recipientUserId == null) return;
        save(recipientUserId, NotificationType.SYSTEM, title, preview(content), targetType, targetId, null);
    }

    /**
     * 公告发布后群发给启用用户。
     * 用户量级较大时应改为异步分批，本方法按批次 saveAll 控制单次事务压力。
     */
    public int notifyAllUsers(String title, String content, Long announcementId) {
        List<Long> userIds = userRepository.findEnabledUserIds();
        if (userIds.isEmpty()) return 0;

        List<Notification> batch = new ArrayList<>(BATCH_SIZE);
        int total = 0;
        for (Long userId : userIds) {
            Notification notification = build(userId, NotificationType.SYSTEM, title, preview(content),
                    TARGET_ANNOUNCEMENT, announcementId, null);
            batch.add(notification);
            if (batch.size() >= BATCH_SIZE) {
                notificationRepository.saveAll(batch);
                total += batch.size();
                batch.clear();
            }
        }
        if (!batch.isEmpty()) {
            notificationRepository.saveAll(batch);
            total += batch.size();
        }
        log.info("公告群发完成, announcementId={}, 接收人数={}", announcementId, total);
        return total;
    }

    // ==================== 用户侧查询与操作 ====================

    public PageResult<Notification> page(Long userId, NotificationType type, NotificationStatus status,
                                         int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), clampSize(size));
        Page<Notification> result = notificationRepository.search(
                userId, type, status, NotificationStatus.DELETED, pageable);
        return PageResult.of(result);
    }

    public long unreadCount(Long userId) {
        return notificationRepository.countByRecipientUserIdAndStatus(userId, NotificationStatus.UNREAD);
    }

    @Transactional
    public void markRead(Long userId, Long id) {
        Notification notification = ownedNotification(userId, id);
        if (notification.getStatus() == NotificationStatus.UNREAD) {
            notification.setStatus(NotificationStatus.READ);
            notification.setReadTime(LocalDateTime.now());
            notificationRepository.save(notification);
        }
    }

    @Transactional
    public int markAllRead(Long userId) {
        return notificationRepository.markAllRead(userId, NotificationStatus.READ,
                NotificationStatus.UNREAD, LocalDateTime.now());
    }

    /** 删除采用状态标记，保留记录便于审计 */
    @Transactional
    public void delete(Long userId, Long id) {
        Notification notification = ownedNotification(userId, id);
        notification.setStatus(NotificationStatus.DELETED);
        notificationRepository.save(notification);
    }

    // ==================== 内部方法 ====================

    private Notification ownedNotification(Long userId, Long id) {
        Notification notification = notificationRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("通知不存在"));
        if (!notification.getRecipientUserId().equals(userId)
                || notification.getStatus() == NotificationStatus.DELETED) {
            throw new RuntimeException("通知不存在");
        }
        return notification;
    }

    private void save(Long recipientUserId, NotificationType type, String title, String content,
                      String targetType, Long targetId, Long actorUserId) {
        notificationRepository.save(build(recipientUserId, type, title, content, targetType, targetId, actorUserId));
    }

    private Notification build(Long recipientUserId, NotificationType type, String title, String content,
                               String targetType, Long targetId, Long actorUserId) {
        Notification notification = new Notification();
        notification.setRecipientUserId(recipientUserId);
        notification.setType(type);
        notification.setStatus(NotificationStatus.UNREAD);
        notification.setTitle(title);
        notification.setContent(content);
        notification.setTargetType(targetType);
        notification.setTargetId(targetId);
        notification.setActorUserId(actorUserId);
        notification.setCreateTime(LocalDateTime.now());
        return notification;
    }

    private String nicknameOf(Long userId) {
        if (userId == null) return "用户";
        return userRepository.findById(userId)
                .map(User::getNickname)
                .filter(name -> name != null && !name.isBlank())
                .orElse("用户");
    }

    private String preview(String content) {
        if (content == null) return "";
        String plain = content.trim();
        return plain.length() <= CONTENT_PREVIEW_LENGTH
                ? plain
                : plain.substring(0, CONTENT_PREVIEW_LENGTH) + "...";
    }

    private int clampSize(int size) {
        if (size <= 0) return 20;
        return Math.min(size, 50);
    }
}
